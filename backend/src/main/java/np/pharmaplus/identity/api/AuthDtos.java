package np.pharmaplus.identity.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.Map;
import java.util.Set;

public final class AuthDtos {

    private AuthDtos() {
    }

    public record LoginRequest(
            @NotBlank @Size(max = IdentityLimits.USERNAME_MAX) String username,
            @NotBlank @Size(max = IdentityLimits.PASSWORD_INPUT_MAX) String password) {

        /** Records print every field by default. This one must never print the password. */
        @Override
        public String toString() {
            return "LoginRequest[username=" + username + ", password=***]";
        }
    }

    public record ChangePasswordRequest(
        @NotBlank @Size(max = IdentityLimits.PASSWORD_INPUT_MAX) String currentPassword,
        @NotBlank @Size(max = IdentityLimits.PASSWORD_INPUT_MAX) String newPassword) {

    @Override
    public String toString() {
        return "ChangePasswordRequest[currentPassword=***, newPassword=***]";
    }
}

/** What the SPA needs to show the user and decide which screens and buttons to enable. */
public record CurrentUser(
    Long userId,
    String username,
    String displayName,
    boolean mustChangePassword,
    Map<String, Set<AccessScope>> permissions,
    Integer idleTimeoutSeconds) {           // this session's idle timeout (fixed at sign-in); null without a session
}
}