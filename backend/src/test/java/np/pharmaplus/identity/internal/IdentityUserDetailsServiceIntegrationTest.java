package np.pharmaplus.identity.internal;

import np.pharmaplus.identity.api.AccessScope;
import np.pharmaplus.identity.api.PharmaUserPrincipal;
import np.pharmaplus.support.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Loading users for login against real SQL Server: grants, scopes, status, and session-safety.
 * Each test creates its own user (unique username) and never depends on another test.
 */
@SpringBootTest
class IdentityUserDetailsServiceIntegrationTest extends AbstractIntegrationTest {

    private static final AtomicInteger SEQ = new AtomicInteger();

    @Autowired IdentityUserDetailsService service;
    @Autowired AppUserRepository users;
    @Autowired RoleRepository roles;
    @Autowired UserRoleScopeRepository grants;
    @Autowired PasswordEncoder encoder;
    @Autowired JdbcTemplate jdbc;

    @Test
    void mergesPermissionsAndScopesFromAllActiveGrants() {
        AppUser user = createUser();
        long companyId = createCompany();
        grant(user, "STAFF", AccessScope.global());
        grant(user, "BRANCH_MANAGER", AccessScope.company(companyId));

        PharmaUserPrincipal p = load(user.getUsername());

        assertThat(p.getAuthorities()).extracting(GrantedAuthority::getAuthority)
                .containsExactlyInAnyOrder("organization.read", "organization.location.manage", "identity.user.read", "sales.override", "catalog.read",
                                            "inventory.read", "inventory.adjust", "inventory.transfer", "inventory.requisition", "procurement.read", "procurement.supplier.manage", "procurement.order.manage", "procurement.receive", "procurement.return", "sales.sell", "sales.read", "sales.return");
        assertThat(p.scopesFor("organization.read"))
                .containsExactlyInAnyOrder(AccessScope.global(), AccessScope.company(companyId));
        assertThat(p.scopesFor("organization.location.manage")).containsExactly(AccessScope.company(companyId));
        assertThat(p.hasPermission("organization.company.manage")).isFalse();
    }

    @Test
    void usernameIsNormalisedBeforeLookup() {
        AppUser user = createUser();
        PharmaUserPrincipal p = load("  " + user.getUsername().toUpperCase(Locale.ROOT) + " ");
        assertThat(p.getUsername()).isEqualTo(user.getUsername());
    }

    @Test
    void unknownOrMalformedUsernameIsNotFound_withoutSayingWhy() {
        assertThatThrownBy(() -> service.loadUserByUsername("no.such.user"))
                .isInstanceOf(UsernameNotFoundException.class).hasMessage("User not found");
        assertThatThrownBy(() -> service.loadUserByUsername("x"))          // invalid format
                .isInstanceOf(UsernameNotFoundException.class).hasMessage("User not found");
    }

    @Test
    void revokedGrantsGiveNoPermissions() {
        AppUser user = createUser();
        UserRoleScope grant = grant(user, "STAFF", AccessScope.global());
        grant.revoke("tester", Instant.now());
        grants.saveAndFlush(grant);

        assertThat(load(user.getUsername()).getAuthorities()).isEmpty();
    }

    @Test
    void inactiveUserIsDisabled() {
        AppUser user = createUser();
        user.deactivate();
        users.saveAndFlush(user);

        assertThat(load(user.getUsername()).isEnabled()).isFalse();
    }

    @Test
    void lockedUserIsLocked() {
        AppUser user = createUser();
        user.recordFailedLogin(Instant.now(), 1, Duration.ofMinutes(15));   // 1 attempt allowed → locked now
        users.saveAndFlush(user);

        assertThat(load(user.getUsername()).isAccountNonLocked()).isFalse();
    }

    @Test
    void hashIsLoadedForLoginButNeverPrinted_andErasable() {
        PharmaUserPrincipal p = load(createUser().getUsername());

        assertThat(p.getPassword()).startsWith("{bcrypt}");
        assertThat(p.toString()).doesNotContain("bcrypt");
        p.eraseCredentials();
        assertThat(p.getPassword()).isNull();
    }

    @Test
    void principalSurvivesSerialization_asSpringSessionStoresIt() throws Exception {
        AppUser user = createUser();
        grant(user, "STAFF", AccessScope.global());
        PharmaUserPrincipal original = load(user.getUsername());
        original.eraseCredentials();

        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ObjectOutputStream out = new ObjectOutputStream(bytes)) {
            out.writeObject(original);
        }
        PharmaUserPrincipal copy;
        try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
            copy = (PharmaUserPrincipal) in.readObject();
        }

        assertThat(copy).isEqualTo(original);
        assertThat(copy.getUserId()).isEqualTo(original.getUserId());
        assertThat(copy.scopesFor("organization.read")).containsExactly(AccessScope.global());
    }

    // ---- helpers ---------------------------------------------------------------

    private PharmaUserPrincipal load(String username) {
        return (PharmaUserPrincipal) service.loadUserByUsername(username);
    }

    private AppUser createUser() {
        return users.saveAndFlush(new AppUser("user" + SEQ.incrementAndGet(), "Test User", encoder.encode("Correct-Horse-1")));
    }

    private UserRoleScope grant(AppUser user, String roleCode, AccessScope scope) {
        Role role = roles.findByCode(roleCode).orElseThrow();
        return grants.saveAndFlush(new UserRoleScope(user, role, scope));
    }

    /** A real company row, because scoped grants have foreign keys to it. */
    private long createCompany() {
        int n = SEQ.incrementAndGet();
        return jdbc.queryForObject("""
                INSERT INTO company (code, name, pan_vat_no, created_at, created_by, updated_at, updated_by)
                OUTPUT inserted.id
                VALUES (?, 'Identity Test Co', ?, SYSUTCDATETIME(), 'test', SYSUTCDATETIME(), 'test')
                """, Long.class, "IDC-" + n, String.valueOf(800_000_000 + n));
    }
}