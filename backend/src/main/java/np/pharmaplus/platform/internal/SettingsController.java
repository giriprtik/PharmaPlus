package np.pharmaplus.platform.internal;

import jakarta.validation.Valid;
import np.pharmaplus.platform.api.SettingDtos.ResetSettingRequest;
import np.pharmaplus.platform.api.SettingDtos.SettingView;
import np.pharmaplus.platform.api.SettingDtos.UpdateSettingRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/settings")
class SettingsController {

    private final SettingsService settings;

    SettingsController(SettingsService settings) {
        this.settings = settings;
    }

    @GetMapping
    List<SettingView> all() {
        return settings.all();
    }

    @GetMapping("/client")
    Map<String, String> client() {
        return settings.clientValues();
    }

    @PutMapping("/{key}")
    SettingView update(@PathVariable String key, @Valid @RequestBody UpdateSettingRequest body) {
        return settings.update(key, body.value(), body.version());
    }

    @PostMapping("/{key}/reset")
    SettingView reset(@PathVariable String key, @RequestBody ResetSettingRequest body) {
        return settings.reset(key, body.version());
    }
}