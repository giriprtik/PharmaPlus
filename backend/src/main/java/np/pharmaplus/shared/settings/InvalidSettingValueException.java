package np.pharmaplus.shared.settings;

/** Thrown by SettingKey.normalize; the settings service maps it to a problem response (File 2). */
public class InvalidSettingValueException extends RuntimeException {

    public enum Reason { NOT_A_NUMBER, TOO_PRECISE, OUT_OF_RANGE }

    private final transient SettingKey setting;
    private final Reason reason;

    public InvalidSettingValueException(SettingKey setting, Reason reason) {
        super(setting.key() + ": " + reason);
        this.setting = setting;
        this.reason = reason;
    }

    public SettingKey setting() { return setting; }
    public Reason reason() { return reason; }
}