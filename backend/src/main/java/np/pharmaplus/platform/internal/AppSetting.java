package np.pharmaplus.platform.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import np.pharmaplus.shared.domain.BaseEntity;

/** An admin-changed setting. No row = default (SettingKey). */
@Entity
@Table(name = "app_setting")
class AppSetting extends BaseEntity {

    @Column(name = "setting_key", nullable = false, updatable = false, length = 100)
    private String key;

    @Column(name = "setting_value", nullable = false, length = 200)
    private String value;

    protected AppSetting() {}

    AppSetting(String key, String value) {
        this.key = key;
        this.value = value;
    }

    void changeValue(String value) { this.value = value; }

    String getKey() { return key; }
    String getValue() { return value; }
}