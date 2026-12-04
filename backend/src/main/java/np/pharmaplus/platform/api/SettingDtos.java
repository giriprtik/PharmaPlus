package np.pharmaplus.platform.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import np.pharmaplus.shared.settings.SettingKey;

import java.time.Instant;

public final class SettingDtos {

    private SettingDtos() {}

    /** One setting for the admin screen. changed=false → default in effect, version null. */
    public record SettingView(String key, String type, String value, String defaultValue, String min, String max,
                              boolean clientVisible, boolean changed, Integer version,
                              String updatedBy, Instant updatedAt) {}

    /** version: the one you saw (null if the setting was at its default). */
    public record UpdateSettingRequest(@NotBlank @Size(max = SettingKey.MAX_RAW_LENGTH) String value, Integer version) {}

    public record ResetSettingRequest(Integer version) {}
}