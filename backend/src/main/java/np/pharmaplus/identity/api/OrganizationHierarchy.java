package np.pharmaplus.identity.api;

import java.util.Optional;

/** "Is X inside Y?" Implemented by the organization module; used only for READ looking up. */
public interface OrganizationHierarchy {

    boolean branchInCompany(long branchId, long companyId);

    boolean locationInBranch(long locationId, long branchId);

    boolean locationInCompany(long locationId, long companyId);

    /**
     * The full chain (company, branch, location) for a scope, or empty if it doesn't exist.
     * GLOBAL has no target: callers handle it separately.
     */
    Optional<ScopeTarget> targetOf(AccessScope scope);

    /** Human-readable path, e.g. "Kathmandu Pharma / Thamel / Counter 1". Empty for GLOBAL or unknown ids. */
    Optional<String> describe(AccessScope scope);
}