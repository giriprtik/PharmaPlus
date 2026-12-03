package np.pharmaplus.identity.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public final class OverrideDtos {

    private OverrideDtos() {
    }

    public record OverrideRequest(
            @NotNull OverrideAction action,
            @NotBlank @Size(max = 100) String targetRef,
            @NotNull Long locationId,
            @Size(max = 500) String reason,
            @NotBlank @Size(max = IdentityLimits.USERNAME_MAX) String supervisorUsername,
            @NotBlank @Size(max = IdentityLimits.PASSWORD_INPUT_MAX) String supervisorPassword) {

        @Override
        public String toString() {
            return "OverrideRequest[action=" + action + ", targetRef=" + targetRef + ", locationId=" + locationId
                    + ", supervisorUsername=" + supervisorUsername + ", supervisorPassword=***]";
        }
    }

    public record OverrideResponse(String approvalToken, Instant expiresAt, String approvedBy) {

        @Override
        public String toString() {
            return "OverrideResponse[approvalToken=***, expiresAt=" + expiresAt + ", approvedBy=" + approvedBy + "]";
        }
    }
}