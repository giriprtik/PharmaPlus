package np.pharmaplus.shared.audit;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AuditEventTest {

    @ParameterizedTest
    @ValueSource(strings = {"password", "passwordHash", "temporaryPassword", "sessionId", "csrfToken", "apiSecret", "otp"})
    void secretLookingFieldsAreRefused(String key) {
        assertThatThrownBy(() -> AuditEvent.of(AuditAction.USER_CREATED).after(Map.of(key, "x")))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining(key);
    }

    @Test
    void ordinaryFieldsAndNullValuesAreKept() {
        Map<String, Object> fields = new HashMap<>();
        fields.put("displayName", "Sita Rai");
        fields.put("email", null);

        AuditEvent event = AuditEvent.of(AuditAction.USER_PROFILE_UPDATED).entity("AppUser", 5L).after(fields);

        assertThat(event.after()).containsEntry("displayName", "Sita Rai").containsEntry("email", null);
        assertThat(event.entityId()).isEqualTo("5");
    }

    @Test
    void longReasonIsCutNotRejected() {
        AuditEvent event = AuditEvent.of(AuditAction.OVERRIDE_APPROVED).reason("x".repeat(900));
        assertThat(event.reason()).hasSize(AuditEvent.MAX_REASON).endsWith("…");
    }

    @Test
    void oversizedIdentifiersAreRejected() {
        assertThatThrownBy(() -> AuditEvent.of(AuditAction.USER_CREATED).entity("AppUser", "9".repeat(65)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void everyActionFitsTheColumn() {
        for (AuditAction action : AuditAction.values()) {
            assertThat(action.name()).hasSizeLessThanOrEqualTo(60);
        }
    }
}