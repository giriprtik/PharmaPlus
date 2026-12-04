package np.pharmaplus.identity.internal;

import np.pharmaplus.identity.api.AccessScope;
import np.pharmaplus.shared.audit.RecordingAuditLog;
import np.pharmaplus.shared.settings.TestSettings;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.support.TransactionOperations;

import java.util.Optional;

import static np.pharmaplus.identity.internal.FirstAdminBootstrap.Outcome.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class FirstAdminBootstrapTest {

    private static final String GOOD_PASSWORD = "First-Admin-Pass-1";

    private final AppUserRepository users = mock(AppUserRepository.class);
    private final RoleRepository roles = mock(RoleRepository.class);
    private final UserRoleScopeRepository grants = mock(UserRoleScopeRepository.class);
    private final PasswordEncoder encoder = new PasswordConfig().passwordEncoder();
    private final PasswordPolicy policy = new PasswordPolicy(TestSettings.defaults(), encoder);
    private final Role adminRole = mock(Role.class);
    private final RecordingAuditLog audit = new RecordingAuditLog();

    @Test
    void createsAMustChangeSystemAdmin_whenNoUsersAndConfigured() {
        when(users.count()).thenReturn(0L);
        when(users.saveAndFlush(any())).thenAnswer(call -> call.getArgument(0));
        when(roles.findByCode("SYSTEM_ADMIN")).thenReturn(Optional.of(adminRole));

        assertThat(bootstrap("Admin.One", GOOD_PASSWORD).bootstrap()).isEqualTo(CREATED);

        ArgumentCaptor<AppUser> user = ArgumentCaptor.forClass(AppUser.class);
        verify(users).saveAndFlush(user.capture());
        assertThat(user.getValue().getUsername()).isEqualTo("admin.one");
        assertThat(user.getValue().isMustChangePassword()).isTrue();
        assertThat(encoder.matches(GOOD_PASSWORD, user.getValue().getPasswordHash())).isTrue();

        ArgumentCaptor<UserRoleScope> grant = ArgumentCaptor.forClass(UserRoleScope.class);
        verify(grants).saveAndFlush(grant.capture());
        assertThat(grant.getValue().getRole()).isSameAs(adminRole);
        assertThat(grant.getValue().scope()).isEqualTo(AccessScope.global());
    }

    @Test
    void doesNothingWhenUsersExist() {
        when(users.count()).thenReturn(3L);

        assertThat(bootstrap("admin.one", GOOD_PASSWORD).bootstrap()).isEqualTo(USERS_EXIST);
        verify(users, never()).saveAndFlush(any());
    }

    @Test
    void onlyWarnsWhenNoUsersAndNotConfigured() {
        when(users.count()).thenReturn(0L);

        assertThat(bootstrap("", "").bootstrap()).isEqualTo(NOT_CONFIGURED);
        verify(users, never()).saveAndFlush(any());
    }

    @Test
    void halfConfiguredFailsStartup() {
        assertThatThrownBy(() -> bootstrap("admin.one", "").bootstrap())
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("or neither");
    }

    @Test
    void weakPasswordFailsStartup_withoutRevealingIt() {
        when(users.count()).thenReturn(0L);

        assertThatThrownBy(() -> bootstrap("admin.one", "short").bootstrap())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("TOO_SHORT")
                .hasMessageNotContaining("short\"").satisfies(e -> assertThat(e.getMessage()).doesNotContain(": short"));
    }

    @Test
    void anotherInstanceCreatingItFirstIsNotAnError() {
        when(users.count()).thenReturn(0L);
        when(users.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("duplicate username"));

        assertThat(bootstrap("admin.one", GOOD_PASSWORD).bootstrap()).isEqualTo(CREATED_ELSEWHERE);
    }

    @Test
    void propertiesNeverPrintThePassword() {
        assertThat(new BootstrapAdminProperties("admin.one", GOOD_PASSWORD, null).toString())
                .doesNotContain(GOOD_PASSWORD);
    }

    private FirstAdminBootstrap bootstrap(String username, String password) {
        return new FirstAdminBootstrap(new BootstrapAdminProperties(username, password, null),
                users, roles, grants, policy, encoder, TransactionOperations.withoutTransaction(), audit);
    }
}