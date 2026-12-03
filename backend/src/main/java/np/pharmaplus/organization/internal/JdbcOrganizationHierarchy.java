package np.pharmaplus.organization.internal;

import np.pharmaplus.identity.api.OrganizationHierarchy;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import np.pharmaplus.identity.api.AccessScope;
import np.pharmaplus.identity.api.ScopeTarget;

import java.util.Optional;

/** Primary-key lookups only; called during authorization, so keep them this cheap. */
@Component
class JdbcOrganizationHierarchy implements OrganizationHierarchy {

    private final JdbcTemplate jdbc;

    JdbcOrganizationHierarchy(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean branchInCompany(long branchId, long companyId) {
        return exists("SELECT COUNT(*) FROM branch WHERE id = ? AND company_id = ?", branchId, companyId);
    }

    @Override
    public boolean locationInBranch(long locationId, long branchId) {
        return exists("SELECT COUNT(*) FROM location WHERE id = ? AND branch_id = ?", locationId, branchId);
    }

    @Override
    public boolean locationInCompany(long locationId, long companyId) {
        return exists("""
                SELECT COUNT(*) FROM location l JOIN branch b ON b.id = l.branch_id
                WHERE l.id = ? AND b.company_id = ?""", locationId, companyId);
    }

    private boolean exists(String sql, Object... args) {
        Integer count = jdbc.queryForObject(sql, Integer.class, args);
        return count != null && count > 0;
    }

    @Override
    public Optional<ScopeTarget> targetOf(AccessScope scope) {
        return switch (scope.level()) {
            case GLOBAL -> Optional.empty();
            case COMPANY -> exists("SELECT COUNT(*) FROM company WHERE id = ?", scope.id())
                    ? Optional.of(new ScopeTarget(scope.id(), null, null)) : Optional.empty();
            case BRANCH -> jdbc.query("SELECT company_id FROM branch WHERE id = ?",
                            (rs, i) -> new ScopeTarget(rs.getLong(1), scope.id(), null), scope.id())
                    .stream().findFirst();
            case LOCATION -> jdbc.query("""
                            SELECT b.company_id, l.branch_id FROM location l JOIN branch b ON b.id = l.branch_id
                            WHERE l.id = ?""",
                            (rs, i) -> new ScopeTarget(rs.getLong(1), rs.getLong(2), scope.id()), scope.id())
                    .stream().findFirst();
        };
    }
}