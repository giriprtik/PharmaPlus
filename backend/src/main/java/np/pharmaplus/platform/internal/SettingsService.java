package np.pharmaplus.platform.internal;

import np.pharmaplus.platform.api.PlatformErrors;
import np.pharmaplus.platform.api.SettingDtos.SettingView;
import np.pharmaplus.shared.audit.AuditAction;
import np.pharmaplus.shared.audit.AuditEvent;
import np.pharmaplus.shared.audit.AuditLog;
import np.pharmaplus.shared.error.BusinessException;
import np.pharmaplus.shared.settings.InvalidSettingValueException;
import np.pharmaplus.shared.settings.SettingKey;
import np.pharmaplus.shared.settings.Settings;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * Current settings: defaults from SettingKey, overridden by app_setting rows.
 * Reads come from a short-lived snapshot (login and POS read settings on every request).
 */
@Service
class SettingsService implements Settings {

    static final Duration CACHE_TTL = Duration.ofSeconds(30);

    private record Stored(String value, Integer version, String updatedBy, Instant updatedAt) {}

    private record Snapshot(Map<String, Stored> byKey, Instant loadedAt) {}

    private final AppSettingRepository repository;
    private final Clock clock;
    private final AuditLog audit;
    private volatile Snapshot snapshot;

    SettingsService(AppSettingRepository repository, Clock clock, AuditLog audit) {
        this.repository = repository;
        this.clock = clock;
        this.audit = audit;
    }

    @Override
    public BigDecimal value(SettingKey key) {
        Stored stored = current().get(key.key());
        return stored == null ? new BigDecimal(key.defaultValue()) : key.parseStored(stored.value());
    }

    /** Admin screen: always fresh from the database. */
    @Transactional(readOnly = true)
    public List<SettingView> all() {
        Map<String, Stored> fresh = load();
        return Arrays.stream(SettingKey.values()).map(k -> view(k, fresh.get(k.key()))).toList();
    }

    /** Values any signed-in user may see (UI idle timeout, POS limits). */
    public Map<String, String> clientValues() {
        Map<String, String> values = new LinkedHashMap<>();
        for (SettingKey key : SettingKey.values()) {
            if (key.clientVisible()) {
                values.put(key.key(), value(key).toPlainString());
            }
        }
        return values;
    }

    @Transactional
    public SettingView update(String keyName, String rawValue, Integer expectedVersion) {
        SettingKey key = resolve(keyName);
        String value;
        try {
            value = key.normalize(rawValue);
        } catch (InvalidSettingValueException e) {
            throw invalid(e);
        }
        AppSetting row = repository.findByKey(key.key()).orElse(null);
        checkVersion(key, row, expectedVersion);
        String oldValue = row == null ? key.defaultValue() : key.parseStored(row.getValue()).toPlainString();
        if (row == null) {
            row = new AppSetting(key.key(), value);
        } else {
            row.changeValue(value);
        }
        AppSetting saved;
        try {
            saved = repository.saveAndFlush(row);
        } catch (DuplicateKeyException insertRace) {   // two admins set the same default at once (uq_app_setting_key)
            throw conflict(key);
        }
        audit.record(AuditEvent.of(AuditAction.SETTING_CHANGED).entity("Setting", key.key())
        .before(Map.of("value", oldValue)).after(Map.of("value", value)));
        evictAfterCommit();
        return view(key, stored(saved));
    }

    @Transactional
    public SettingView reset(String keyName, Integer expectedVersion) {
        SettingKey key = resolve(keyName);
        AppSetting row = repository.findByKey(key.key()).orElse(null);
        if (row != null) {
            checkVersion(key, row, expectedVersion);
            repository.delete(row);
            repository.flush();
            audit.record(AuditEvent.of(AuditAction.SETTING_RESET).entity("Setting", key.key())
            .before(Map.of("value", key.parseStored(row.getValue()).toPlainString()))
            .after(Map.of("value", key.defaultValue())));
            evictAfterCommit();
        }
        return view(key, null);
    }

    /** Tests only. */
    void evictCache() {
        snapshot = null;
    }

    // ---- internals ----

    private Map<String, Stored> current() {
        Snapshot s = snapshot;
        Instant now = clock.instant();
        if (s == null || s.loadedAt().plus(CACHE_TTL).isBefore(now)) {
            s = new Snapshot(load(), now);
            snapshot = s;
        }
        return s.byKey();
    }

    private Map<String, Stored> load() {
        return repository.findAll().stream()
                .collect(Collectors.toUnmodifiableMap(AppSetting::getKey, SettingsService::stored));
    }

    private void evictAfterCommit() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    snapshot = null;
                }
            });
        } else {
            snapshot = null;
        }
    }

    private static SettingKey resolve(String keyName) {
        return SettingKey.fromKey(keyName).orElseThrow(() ->
                new BusinessException(PlatformErrors.UNKNOWN_SETTING, "There is no such setting."));
    }

    private static void checkVersion(SettingKey key, AppSetting row, Integer expectedVersion) {
        Integer actual = row == null ? null : row.getVersion();
        if (!Objects.equals(actual, expectedVersion)) {
            throw conflict(key);
        }
    }

    private static ObjectOptimisticLockingFailureException conflict(SettingKey key) {
        return new ObjectOptimisticLockingFailureException(AppSetting.class, key.key());
    }

    private static BusinessException invalid(InvalidSettingValueException e) {
        SettingKey key = e.setting();
        return new BusinessException(PlatformErrors.INVALID_SETTING_VALUE, "The value is not allowed for this setting.",
                Map.of("setting", key.key(), "reason", e.reason().name(),
                       "min", key.min().toPlainString(), "max", key.max().toPlainString()));
    }

    private static Stored stored(AppSetting row) {
        return new Stored(row.getValue(), row.getVersion(), row.getUpdatedBy(), row.getUpdatedAt());
    }

    private static SettingView view(SettingKey key, Stored s) {
        String value = s == null ? key.defaultValue() : key.parseStored(s.value()).toPlainString();
        return new SettingView(key.key(), key.type().name(), value, key.defaultValue(),
                key.min().toPlainString(), key.max().toPlainString(), key.clientVisible(),
                s != null, s == null ? null : s.version(),
                s == null ? null : s.updatedBy(), s == null ? null : s.updatedAt());
    }
}