package np.pharmaplus.identity.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import np.pharmaplus.identity.api.IdentityLimits;
import np.pharmaplus.shared.domain.BaseEntity;
import np.pharmaplus.shared.domain.Text;
import org.hibernate.annotations.Nationalized;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * A person who can log in. Maps to dbo.app_user (V004).
 *
 * Holds only a password HASH. Lockout state lives here, so it survives restarts and
 * works across several app servers. No setters: every change goes through a method
 * that keeps the rules.
 */
@Entity
@Table(name = "app_user")
public class AppUser extends BaseEntity {

    /** Same rule as ck_app_user_username: lower case a-z 0-9 . _ -, 3-50 characters. */
    private static final Pattern USERNAME = Pattern.compile(
            "^[a-z0-9._-]{" + IdentityLimits.USERNAME_MIN + "," + IdentityLimits.USERNAME_MAX + "}$");

    @Column(name = "username", nullable = false, updatable = false, length = IdentityLimits.USERNAME_MAX)
    private String username;

    @Nationalized
    @Column(name = "display_name", nullable = false, length = IdentityLimits.DISPLAY_NAME_MAX)
    private String displayName;

    @Column(name = "email", length = IdentityLimits.EMAIL_MAX)
    private String email;

    @Column(name = "password_hash", nullable = false, length = IdentityLimits.PASSWORD_HASH_MAX)
    private String passwordHash;

    @Column(name = "must_change_password", nullable = false)
    private boolean mustChangePassword = true;

    @Column(name = "failed_login_count", nullable = false)
    private int failedLoginCount;

    @Column(name = "locked_until")
    private Instant lockedUntil;

    @Column(name = "last_login_at")
    private Instant lastLoginAt;

    @Column(name = "password_changed_at")
    private Instant passwordChangedAt;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    protected AppUser() { }   // for JPA

    /** New users must change their password at first login (mustChangePassword = true). */
    public AppUser(String username, String displayName, String passwordHash) {
        this.username = normalizeUsername(username);
        updateProfile(displayName, null);
        this.passwordHash = requireHash(passwordHash);
    }

    /**
     * THE username rule, used when creating users AND when logging in, so both always agree.
     * " Ram.Sharma " -> "ram.sharma". Locale.ROOT: same result on every server.
     */
    public static String normalizeUsername(String raw) {
        if (raw == null) {
            throw new IllegalArgumentException("username is required");
        }
        String value = raw.strip().toLowerCase(Locale.ROOT);
        if (!USERNAME.matcher(value).matches()) {
            throw new IllegalArgumentException("username must be 3-50 characters: a-z, 0-9, . _ or -");
        }
        return value;
    }

    public void updateProfile(String displayName, String email) {
        this.displayName = Text.required(displayName, "displayName", IdentityLimits.DISPLAY_NAME_MAX);
        this.email = Text.optional(email, "email", IdentityLimits.EMAIL_MAX);
    }

    /** The user chose a new password: clears the forced-change flag and any lockout. */
    public void changePassword(String newHash, Instant now) {
        this.passwordHash = requireHash(newHash);
        this.mustChangePassword = false;
        this.passwordChangedAt = Objects.requireNonNull(now, "now");
        clearLockout();
    }

    /** An admin set a temporary password: the user must change it at next login. */
    public void resetPassword(String temporaryHash) {
        this.passwordHash = requireHash(temporaryHash);
        this.mustChangePassword = true;
        clearLockout();
    }

    public void recordSuccessfulLogin(Instant now) {
        this.lastLoginAt = Objects.requireNonNull(now, "now");
        clearLockout();
    }

    /**
     * Counts a failed login. After maxAttempts failures the account is locked for lockFor,
     * and the counter restarts (a fresh set of attempts once the lock expires).
     * Returns true if this failure locked the account.
     */
    public boolean recordFailedLogin(Instant now, int maxAttempts, Duration lockFor) {
        failedLoginCount++;
        if (failedLoginCount >= maxAttempts) {
            lockedUntil = now.plus(lockFor);
            failedLoginCount = 0;
            return true;
        }
        return false;
    }

    public boolean isLocked(Instant now) {
        return lockedUntil != null && now.isBefore(lockedUntil);
    }

    public void deactivate() { this.active = false; }
    public void activate()   { this.active = true; }

    /** Admin unlock: clears failed attempts and any lock. */
    public void unlock() {
        clearLockout();
    }

    private void clearLockout() {
        this.failedLoginCount = 0;
        this.lockedUntil = null;
    }

    /** Guard against a bug passing a RAW password: Spring hashes always start with "{id}". */
    private static String requireHash(String hash) {
        if (hash == null || !hash.startsWith("{") || hash.length() > IdentityLimits.PASSWORD_HASH_MAX) {
            throw new IllegalArgumentException("passwordHash must be an encoded hash, never a raw password");
        }
        return hash;
    }

    public String getUsername()          { return username; }
    public String getDisplayName()       { return displayName; }
    public String getEmail()             { return email; }
    /** Only for the password check in Spring Security. Never put it in a DTO or a log line. */
    public String getPasswordHash()      { return passwordHash; }
    public boolean isMustChangePassword() { return mustChangePassword; }
    public int getFailedLoginCount()     { return failedLoginCount; }
    public Instant getLockedUntil()      { return lockedUntil; }
    public Instant getLastLoginAt()      { return lastLoginAt; }
    public Instant getPasswordChangedAt() { return passwordChangedAt; }
    public boolean isActive()            { return active; }
}