package np.pharmaplus.identity.api;

import java.time.Instant;
import java.util.List;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** User administration responses. Role names are translated in the UI from roleCode. */
public final class UserDtos {

    private UserDtos() {
    }

    public record GrantView(Long id, String roleCode, AccessScope scope, String scopeName) {
    }

    public record UserSummary(Long id, String username, String displayName, String email,
                              boolean active, boolean locked, boolean mustChangePassword, Instant lastLoginAt, Integer version) {
    }

    public record UserDetail(UserSummary user, List<GrantView> grants) {
    }

        /** scope: {"level":"GLOBAL"} or {"level":"COMPANY","id":7} (AccessScope validates the combination). */
        public record GrantRequest(
            @NotBlank @Size(max = IdentityLimits.ROLE_CODE_MAX) String roleCode,
            @NotNull AccessScope scope) {
    }

    public record CreateUserRequest(
            @NotBlank @Size(min = IdentityLimits.USERNAME_MIN, max = IdentityLimits.USERNAME_MAX) String username,
            @NotBlank @Size(max = IdentityLimits.DISPLAY_NAME_MAX) String displayName,
            @Email @Size(max = IdentityLimits.EMAIL_MAX) String email,
            @NotBlank @Size(max = IdentityLimits.PASSWORD_INPUT_MAX) String temporaryPassword,
            @NotNull List<@Valid GrantRequest> grants) {

        @Override
        public String toString() {
            return "CreateUserRequest[username=" + username + ", temporaryPassword=***, grants=" + grants + "]";
        }
    }

    public record UpdateProfileRequest(
        @NotBlank @Size(max = IdentityLimits.DISPLAY_NAME_MAX) String displayName,
        @Email @Size(max = IdentityLimits.EMAIL_MAX) String email,
        @NotNull Integer version) {
    }

    public record ResetPasswordRequest(@NotBlank @Size(max = IdentityLimits.PASSWORD_INPUT_MAX) String temporaryPassword) {

        @Override
        public String toString() {
            return "ResetPasswordRequest[temporaryPassword=***]";
        }
    }
}