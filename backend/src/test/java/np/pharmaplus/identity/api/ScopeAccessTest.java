package np.pharmaplus.identity.api;

import np.pharmaplus.identity.api.ScopeAccess.Mode;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** Company 1 → branch 10 → locations 100, 101.   Company 2 → branch 20 → location 200. */
class ScopeAccessTest {
    
    private final OrganizationHierarchy tree = new OrganizationHierarchy() {
        public boolean branchInCompany(long b, long c)   { return (b == 10 && c == 1) || (b == 20 && c == 2); }
        public boolean locationInBranch(long l, long b)  { return ((l == 100 || l == 101) && b == 10) || (l == 200 && b == 20); }
        public boolean locationInCompany(long l, long c) { return ((l == 100 || l == 101) && c == 1) || (l == 200 && c == 2); }
        public java.util.Optional<ScopeTarget> targetOf(AccessScope s) { return java.util.Optional.empty(); }
        public java.util.Optional<String> describe(AccessScope s) { return java.util.Optional.empty(); }
    };

    private static final ScopeTarget COMPANY_1 = new ScopeTarget(1L, null, null);
    private static final ScopeTarget BRANCH_10 = new ScopeTarget(1L, 10L, null);
    private static final ScopeTarget LOCATION_100 = new ScopeTarget(1L, 10L, 100L);
    private static final ScopeTarget LOCATION_200 = new ScopeTarget(2L, 20L, 200L);

    @Test
    void globalCoversEverything() {
        assertThat(covers(AccessScope.global(), LOCATION_200, Mode.MANAGE)).isTrue();
    }

    @Test
    void companyCoversItsOwnTree_only() {
        assertThat(covers(AccessScope.company(1L), LOCATION_100, Mode.MANAGE)).isTrue();
        assertThat(covers(AccessScope.company(1L), LOCATION_200, Mode.MANAGE)).isFalse();
    }

    @Test
    void branchManagesItselfAndItsLocations_butNotItsCompany() {
        assertThat(covers(AccessScope.branch(10L), BRANCH_10, Mode.MANAGE)).isTrue();
        assertThat(covers(AccessScope.branch(10L), LOCATION_100, Mode.MANAGE)).isTrue();
        assertThat(covers(AccessScope.branch(10L), COMPANY_1, Mode.MANAGE)).isFalse();
    }

    @Test
    void branchCanReadUpToItsOwnCompany_only() {
        assertThat(covers(AccessScope.branch(10L), COMPANY_1, Mode.READ)).isTrue();
        assertThat(covers(AccessScope.branch(10L), new ScopeTarget(2L, null, null), Mode.READ)).isFalse();
    }

    @Test
    void locationManagesOnlyItself_butReadsUp() {
        assertThat(covers(AccessScope.location(100L), LOCATION_100, Mode.MANAGE)).isTrue();
        assertThat(covers(AccessScope.location(100L), new ScopeTarget(1L, 10L, 101L), Mode.MANAGE)).isFalse();
        assertThat(covers(AccessScope.location(100L), BRANCH_10, Mode.MANAGE)).isFalse();
        assertThat(covers(AccessScope.location(100L), BRANCH_10, Mode.READ)).isTrue();
        assertThat(covers(AccessScope.location(100L), COMPANY_1, Mode.READ)).isTrue();
    }

    @Test
    void noScopesCoverNothing() {
        assertThat(ScopeAccess.covers(Set.of(), COMPANY_1, Mode.READ, tree)).isFalse();
    }

    private boolean covers(AccessScope scope, ScopeTarget target, Mode mode) {
        return ScopeAccess.covers(Set.of(scope), target, mode, tree);
    }
}