package np.pharmaplus.identity.api;

import java.util.Set;

/**
 * Does any of the user's scopes cover the target?
 *  MANAGE: the scope must be at the target's level or above it (GLOBAL > COMPANY > BRANCH > LOCATION).
 *  READ:   also a scope BELOW the target counts (location staff may read their branch and company).
 * Reused by every module that checks scopes (products, stock, sales...).
 */
public final class ScopeAccess {

    public enum Mode { READ, MANAGE }

    private ScopeAccess() {
    }

    public static boolean covers(Set<AccessScope> scopes, ScopeTarget target, Mode mode, OrganizationHierarchy hierarchy) {
        for (AccessScope scope : scopes) {
            if (coversOne(scope, target, mode, hierarchy)) {
                return true;
            }
        }
        return false;
    }

    private static boolean coversOne(AccessScope scope, ScopeTarget target, Mode mode, OrganizationHierarchy hierarchy) {
        return switch (scope.level()) {
            case GLOBAL -> true;
            case COMPANY -> scope.id().equals(target.companyId());
            case BRANCH -> target.branchId() != null
                    ? scope.id().equals(target.branchId())
                    : mode == Mode.READ && hierarchy.branchInCompany(scope.id(), target.companyId());
            case LOCATION -> {
                if (target.locationId() != null) {
                    yield scope.id().equals(target.locationId());
                }
                if (mode != Mode.READ) {
                    yield false;
                }
                yield target.branchId() != null
                        ? hierarchy.locationInBranch(scope.id(), target.branchId())
                        : hierarchy.locationInCompany(scope.id(), target.companyId());
            }
        };
    }
}