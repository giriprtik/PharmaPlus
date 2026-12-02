package np.pharmaplus.identity.internal;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** First administrator, from environment variables. Used only when app_user is empty. */
@ConfigurationProperties("pharmaplus.bootstrap.admin")
record BootstrapAdminProperties(String username, String password, String displayName) {

    BootstrapAdminProperties {
        if (displayName == null || displayName.isBlank()) {
            displayName = "System Administrator";
        }
    }

    boolean configured() {
        return hasText(username) && hasText(password);
    }

    boolean partiallyConfigured() {
        return hasText(username) != hasText(password);
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    /** Records print every field; this one must never print the password. */
    @Override
    public String toString() {
        return "BootstrapAdminProperties[username=" + username + ", password=***, displayName=" + displayName + "]";
    }
}