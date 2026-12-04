package np.pharmaplus.identity.internal;

import np.pharmaplus.identity.api.AccessScope;
import np.pharmaplus.identity.api.IdentityErrors;
import np.pharmaplus.identity.api.OrganizationHierarchy;
import np.pharmaplus.identity.api.OverrideAction;
import np.pharmaplus.identity.api.OverrideApprovals;
import np.pharmaplus.identity.api.OverrideDtos.OverrideRequest;
import np.pharmaplus.identity.api.OverrideDtos.OverrideResponse;
import np.pharmaplus.identity.api.PharmaUserPrincipal;
import np.pharmaplus.identity.api.ScopeAccess;
import np.pharmaplus.identity.api.ScopeTarget;
import np.pharmaplus.shared.error.BusinessException;
import np.pharmaplus.shared.error.CommonErrors;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import np.pharmaplus.shared.audit.AuditAction;
import np.pharmaplus.shared.audit.AuditEvent;
import np.pharmaplus.shared.audit.AuditLog;
import java.util.LinkedHashMap;
import java.util.Map;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;

/**
 * Supervisor override (ADR-016 D3): a supervisor's credentials, checked on the cashier's request,
 * produce a one-time approval bound to action + target + location + cashier, valid for 2 minutes.
 */
@Service
class OverrideService implements OverrideApprovals {

    static final Duration VALIDITY = Duration.ofMinutes(2);           // setting in Step 7
    static final String OVERRIDE_PERMISSION = "sales.override";
    static final String WORKS_AT_PERMISSION = "organization.read";      // replaced by sales permissions in Step 11

    private final AuthenticationManager authenticationManager;
    private final LoginAttemptService loginAttempts;
    private final OrganizationHierarchy hierarchy;
    private final OverrideApprovalRepository approvals;
    private final Clock clock;
    private final AuditLog audit;
    private final SecureRandom random = new SecureRandom();

    OverrideService(AuthenticationManager authenticationManager, LoginAttemptService loginAttempts,
                    OrganizationHierarchy hierarchy, OverrideApprovalRepository approvals, Clock clock,
                    AuditLog audit) {
        this.authenticationManager = authenticationManager;
        this.loginAttempts = loginAttempts;
        this.hierarchy = hierarchy;
        this.approvals = approvals;
        this.clock = clock;
        this.audit = audit;
    }

    @Transactional
    OverrideResponse approve(PharmaUserPrincipal cashier, OverrideRequest request) {
        ScopeTarget location = hierarchy.targetOf(AccessScope.location(request.locationId()))
                .orElseThrow(() -> new BusinessException(IdentityErrors.SCOPE_NOT_FOUND, "Unknown location."));
        if (!covers(cashier, WORKS_AT_PERMISSION, location)) {
            throw new BusinessException(CommonErrors.ACCESS_DENIED, "You do not work at this location.");
        }

        PharmaUserPrincipal supervisor;
        try {
            supervisor = authenticateSupervisor(request.supervisorUsername(), request.supervisorPassword());
            if (supervisor.isMustChangePassword() || !covers(supervisor, OVERRIDE_PERMISSION, location)) {
                throw rejected();
            }
        } catch (BusinessException rejected) {
            // Kept even though this request fails. Actor = the signed-in cashier; the typed supervisor name is not stored.
            audit.recordIndependently(AuditEvent.of(AuditAction.OVERRIDE_REJECTED)
                    .after(details(request.action(), request.targetRef(), request.locationId(), cashier)));
            throw rejected;
        }

        String token = newToken();
        Instant expiresAt = clock.instant().plus(VALIDITY);
        OverrideApproval saved = approvals.saveAndFlush(new OverrideApproval(sha256(token), request.action(), request.targetRef(),
                request.locationId(), cashier.getUserId(), supervisor.getUserId(), request.reason(), expiresAt));
        audit.record(AuditEvent.of(AuditAction.OVERRIDE_APPROVED).entity("OverrideApproval", saved.getId())
                .actor(supervisor.getUserId(), supervisor.getUsername())
                .reason(request.reason())
                .after(details(request.action(), request.targetRef(), request.locationId(), cashier)));
        return new OverrideResponse(token, expiresAt, supervisor.getUsername());
    }

    @Override
    @Transactional
    public boolean consume(String token, OverrideAction action, String targetRef, long locationId, long requestedByUserId) {
        if (token == null || token.isBlank()) {
            return false;
        }
        boolean used = approvals.consume(sha256(token), action.name(), targetRef, locationId, requestedByUserId, clock.instant()) == 1;
        if (used) {
            Map<String, Object> fields = new LinkedHashMap<>();
            fields.put("action", action.name());
            fields.put("targetRef", targetRef);
            fields.put("locationId", locationId);
            fields.put("cashierId", requestedByUserId);
            audit.record(AuditEvent.of(AuditAction.OVERRIDE_USED).after(fields));
        }
        return used;
    }

    /** Same rules as login: bcrypt limit, status after password, failures count toward THE SUPERVISOR's lockout. */
    private PharmaUserPrincipal authenticateSupervisor(String username, String password) {
        if (PasswordPolicy.exceedsBcryptLimit(password)) {
            loginAttempts.recordFailure(username);
            throw rejected();
        }
        try {
            return (PharmaUserPrincipal) authenticationManager
                    .authenticate(UsernamePasswordAuthenticationToken.unauthenticated(username, password))
                    .getPrincipal();
        } catch (BadCredentialsException wrongPassword) {
            loginAttempts.recordFailure(username);              // REQUIRES_NEW: survives the rollback
            throw rejected();
        } catch (AuthenticationException | IllegalArgumentException other) {
            throw rejected();                                   // locked, inactive, unreadable hash: same answer
        }
    }

    private boolean covers(PharmaUserPrincipal user, String permission, ScopeTarget location) {
        return ScopeAccess.covers(user.scopesFor(permission), location, ScopeAccess.Mode.MANAGE, hierarchy);
    }

    /** Override details for the audit log (LinkedHashMap: targetRef may be null). Never the token. */
    private static Map<String, Object> details(OverrideAction action, String targetRef, Long locationId,
        PharmaUserPrincipal cashier) {
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("action", action == null ? null : action.name());
        fields.put("targetRef", targetRef);
        fields.put("locationId", locationId);
        fields.put("cashierId", cashier.getUserId());
        fields.put("cashier", cashier.getUsername());
        return fields;
    }
    
    private static BusinessException rejected() {
        return new BusinessException(IdentityErrors.OVERRIDE_REJECTED, "Supervisor approval failed.");
    }

    private String newToken() {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}