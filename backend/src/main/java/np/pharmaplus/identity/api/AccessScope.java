package np.pharmaplus.identity.api;

import java.io.Serializable;
import java.util.Objects;
/**
 * WHERE a role applies: everywhere, or one company / branch / location.
 * Used by authorization checks (Step 4, File 10) and by user-management DTOs.
 */
public record AccessScope(Level level, Long id) implements Serializable {
    
    public enum Level { GLOBAL, COMPANY, BRANCH, LOCATION }

    public AccessScope {
        Objects.requireNonNull(level, "level");
        if (level == Level.GLOBAL && id != null) {
            throw new IllegalArgumentException("A GLOBAL scope has no id");
        }
        if (level != Level.GLOBAL && id == null) {
            throw new IllegalArgumentException(level + " scope needs an id");
        }
    }

    public static AccessScope global()                { return new AccessScope(Level.GLOBAL, null); }
    public static AccessScope company(Long companyId) { return new AccessScope(Level.COMPANY, companyId); }
    public static AccessScope branch(Long branchId)   { return new AccessScope(Level.BRANCH, branchId); }
    public static AccessScope location(Long id)       { return new AccessScope(Level.LOCATION, id); }
}