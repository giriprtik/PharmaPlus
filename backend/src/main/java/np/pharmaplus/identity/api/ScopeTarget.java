package np.pharmaplus.identity.api;

import java.util.Objects;

/** What a request touches: a company, optionally a branch in it, optionally a location in that branch. */
public record ScopeTarget(Long companyId, Long branchId, Long locationId) {

    public ScopeTarget {
        Objects.requireNonNull(companyId, "companyId");
        if (locationId != null && branchId == null) {
            throw new IllegalArgumentException("a location target needs its branch");
        }
    }
}