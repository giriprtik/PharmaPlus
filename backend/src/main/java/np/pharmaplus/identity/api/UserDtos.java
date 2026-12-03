package np.pharmaplus.identity.api;

import java.time.Instant;
import java.util.List;

/** User administration responses. Role names are translated in the UI from roleCode. */
public final class UserDtos {

    private UserDtos() {
    }

    public record GrantView(Long id, String roleCode, AccessScope scope) {
    }

    public record UserSummary(Long id, String username, String displayName, String email,
                              boolean active, boolean locked, boolean mustChangePassword, Instant lastLoginAt) {
    }

    public record UserDetail(UserSummary user, List<GrantView> grants) {
    }
}