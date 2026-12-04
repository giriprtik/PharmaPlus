package np.pharmaplus.identity.internal;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import np.pharmaplus.identity.api.AuthDtos.CurrentUser;
import np.pharmaplus.identity.api.AuthDtos.LoginRequest;
import np.pharmaplus.identity.api.IdentityErrors;
import np.pharmaplus.identity.api.PharmaUserPrincipal;
import np.pharmaplus.shared.audit.AuditAction;
import np.pharmaplus.shared.audit.AuditEvent;
import np.pharmaplus.shared.audit.AuditLog;
import np.pharmaplus.shared.error.BusinessException;
import np.pharmaplus.shared.settings.SettingKey;
import np.pharmaplus.shared.settings.Settings;

import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextHolderStrategy;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfLogoutHandler;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.security.authentication.BadCredentialsException;
import np.pharmaplus.identity.api.AuthDtos.ChangePasswordRequest;

import java.time.Clock;
import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;


/**
 * JSON login for the SPA. The steps in login() happen in this exact order:
 * authenticate -> rotate session ID + CSRF token -> save context in session -> stamp login time.
 */
@RestController
@RequestMapping("/api/v1/auth")
class AuthController {

    static final String INVALID_CREDENTIALS_MESSAGE = "Invalid username or password.";
    private static final Logger log = LoggerFactory.getLogger(AuthController.class);

    private final AuthenticationManager authenticationManager;
    private final SessionAuthenticationStrategy sessionStrategy;
    private final SecurityContextRepository contextRepository;
    private final SecurityContextLogoutHandler logoutHandler = new SecurityContextLogoutHandler();
    private final CsrfLogoutHandler csrfLogoutHandler;
    private final SecurityContextHolderStrategy holder = SecurityContextHolder.getContextHolderStrategy();
    private final Clock clock;
    private final LoginAttemptService loginAttempts;
    private final PasswordService passwords;
    private final UserSessions userSessions;
    private final IdentityUserDetailsService userDetailsService;
    private final Settings settings;
    private final AuditLog audit;

    AuthController(AuthenticationManager authenticationManager, SessionAuthenticationStrategy sessionStrategy,
                   SecurityContextRepository contextRepository, CsrfTokenRepository csrfCookieRepository, Clock clock,
                   LoginAttemptService loginAttempts, PasswordService passwords, UserSessions userSessions,
                   IdentityUserDetailsService userDetailsService, Settings settings, AuditLog audit) {
        this.loginAttempts = loginAttempts;
        this.passwords = passwords;
        this.userSessions = userSessions;
        this.userDetailsService = userDetailsService;
        this.authenticationManager = authenticationManager;
        this.sessionStrategy = sessionStrategy;
        this.contextRepository = contextRepository;
        this.logoutHandler.setSecurityContextRepository(contextRepository);
        this.csrfLogoutHandler = new CsrfLogoutHandler(csrfCookieRepository);
        this.clock = clock;
        this.settings = settings;
        this.audit = audit;
    }

    /** Loading the token makes Spring write the XSRF-TOKEN cookie. The SPA reads the cookie, not this body. */
    @GetMapping("/csrf")
    ResponseEntity<Void> csrf(CsrfToken token) {
        token.getToken();
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/login")
    CurrentUser login(@Valid @RequestBody LoginRequest body, HttpServletRequest request, HttpServletResponse response) {
        if (PasswordPolicy.exceedsBcryptLimit(body.password())) {
            // Can never be a valid password; don't let it reach bcrypt.
            loginAttempts.recordFailure(body.username());
            throw new BusinessException(IdentityErrors.INVALID_CREDENTIALS, INVALID_CREDENTIALS_MESSAGE);
        }

        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    UsernamePasswordAuthenticationToken.unauthenticated(body.username(), body.password()));
        } catch (AuthenticationException failed) {
            if (failed instanceof BadCredentialsException) {      // wrong password (or unknown user): count it
                loginAttempts.recordFailure(body.username());
            }
            // Wrong password, unknown user, inactive, locked: all look identical from outside.
            throw new BusinessException(IdentityErrors.INVALID_CREDENTIALS, INVALID_CREDENTIALS_MESSAGE);
        } catch (IllegalArgumentException unreadableHash) {
            // The stored hash has a missing or unknown {algorithm} prefix. That's a data problem for an admin,
            // but the caller must see a normal failure: a 500 would reveal that this username exists.
            // The username is normalised before logging (no raw input, so no newlines injected into logs).
            log.error("Login failed: stored password hash for user '{}' is unreadable: {}",
                    AppUser.normalizeUsername(body.username()), unreadableHash.getMessage());
            throw new BusinessException(IdentityErrors.INVALID_CREDENTIALS, INVALID_CREDENTIALS_MESSAGE);
        }

        sessionStrategy.onAuthentication(authentication, request, response);   // new session ID + new CSRF token

        SecurityContext context = holder.createEmptyContext();
        context.setAuthentication(authentication);
        holder.setContext(context);
        contextRepository.saveContext(context, request, response);              // Spring Security 7: explicit save

        // Idle timeout from settings, fixed for this session's life: a later change applies at the next sign-in,
        // so nobody already at the counter is cut off by an admin's change.
        request.getSession().setMaxInactiveInterval(
                (int) Duration.ofMinutes(settings.intValue(SettingKey.SESSION_IDLE_TIMEOUT_MINUTES)).toSeconds());

        request.getSession().setAttribute(AbsoluteSessionTimeoutFilter.AUTHENTICATED_AT, clock.instant());
        PharmaUserPrincipal principal = (PharmaUserPrincipal) authentication.getPrincipal();
        loginAttempts.recordSuccess(principal.getUserId(), principal.getUsername());
        writeNewCsrfCookie(request);

        return toCurrentUser((PharmaUserPrincipal) authentication.getPrincipal(), request);
    }

    @GetMapping("/me")
    CurrentUser me(@AuthenticationPrincipal PharmaUserPrincipal principal, HttpServletRequest request) {
        return toCurrentUser(principal, request);
    }


    /**
     * Change your own password. Order matters:
     * change (commit) -> end OTHER sessions (while this one still has its old ID) -> rotate this ID -> refresh principal.
     */
    @PostMapping("/password")
    CurrentUser changePassword(@Valid @RequestBody ChangePasswordRequest body,
                               @AuthenticationPrincipal PharmaUserPrincipal principal,
                               HttpServletRequest request, HttpServletResponse response) {
        passwords.changePassword(principal.getUserId(), body.currentPassword(), body.newPassword());

        String thisSession = request.getSession().getId();
        userSessions.endOtherSessions(principal.getUsername(), thisSession);
        request.changeSessionId();

        PharmaUserPrincipal refreshed = (PharmaUserPrincipal) userDetailsService.loadUserByUsername(principal.getUsername());
        refreshed.eraseCredentials();
        SecurityContext context = holder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                refreshed, null, refreshed.getAuthorities()));
        holder.setContext(context);
        contextRepository.saveContext(context, request, response);

        return toCurrentUser(refreshed, request);
    }

    @PostMapping("/logout")
    ResponseEntity<Void> logout(HttpServletRequest request, HttpServletResponse response, Authentication authentication) {
        if (authentication != null && authentication.getPrincipal() instanceof PharmaUserPrincipal p) {
            audit.record(AuditEvent.of(AuditAction.LOGOUT).entity("AppUser", p.getUserId()));
        }
        csrfLogoutHandler.logout(request, response, authentication);
        logoutHandler.logout(request, response, authentication);   // invalidates session (row deleted, cookie expired)
        return ResponseEntity.noContent().build();
    }

    /** The CSRF strategy replaced the token lazily; load it so the new cookie goes out with this response. */
    private static void writeNewCsrfCookie(HttpServletRequest request) {
        if (request.getAttribute(CsrfToken.class.getName()) instanceof CsrfToken token) {
            token.getToken();
        }
    }

private static CurrentUser toCurrentUser(PharmaUserPrincipal p, HttpServletRequest request) {
HttpSession session = request.getSession(false);
return new CurrentUser(p.getUserId(), p.getUsername(), p.getDisplayName(),
        p.isMustChangePassword(), p.permissions(),
        session == null ? null : session.getMaxInactiveInterval());
}
}