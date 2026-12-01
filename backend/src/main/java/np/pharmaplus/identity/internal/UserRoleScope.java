package np.pharmaplus.identity.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import np.pharmaplus.identity.api.AccessScope;
import np.pharmaplus.identity.api.IdentityLimits;
import np.pharmaplus.shared.domain.BaseEntity;
import np.pharmaplus.shared.domain.Text;
import org.hibernate.annotations.Nationalized;

import java.time.Instant;
import java.util.Objects;

/**
 * "User U has role R at scope S." Maps to dbo.user_role_scope (V004).
 *
 * Scope ids are plain Longs, not organization entities: the database enforces the links
 * (foreign keys), while the Java identity module never depends on organization internals.
 * Revoked, never deleted: the history answers "who had access when".
 */
@Entity
@Table(name = "user_role_scope")
public class UserRoleScope extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private AppUser user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "role_id", nullable = false, updatable = false)
    private Role role;

    @Column(name = "company_id", updatable = false)
    private Long companyId;

    @Column(name = "branch_id", updatable = false)
    private Long branchId;

    @Column(name = "location_id", updatable = false)
    private Long locationId;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @Nationalized
    @Column(name = "revoked_by", length = IdentityLimits.REVOKED_BY_MAX)
    private String revokedBy;

    protected UserRoleScope() { }   // for JPA

    public UserRoleScope(AppUser user, Role role, AccessScope scope) {
        this.user = Objects.requireNonNull(user, "user");
        this.role = Objects.requireNonNull(role, "role");
        switch (Objects.requireNonNull(scope, "scope").level()) {
            case GLOBAL   -> { /* all scope ids stay null */ }
            case COMPANY  -> this.companyId = scope.id();
            case BRANCH   -> this.branchId = scope.id();
            case LOCATION -> this.locationId = scope.id();
        }
    }

    public AccessScope scope() {
        if (companyId != null)  return AccessScope.company(companyId);
        if (branchId != null)   return AccessScope.branch(branchId);
        if (locationId != null) return AccessScope.location(locationId);
        return AccessScope.global();
    }

    /** Ends the grant, keeping the row as history. */
    public void revoke(String revokedBy, Instant at) {
        if (revokedAt != null) {
            throw new IllegalStateException("Grant " + getId() + " is already revoked");
        }
        this.revokedBy = Text.required(revokedBy, "revokedBy", IdentityLimits.REVOKED_BY_MAX);
        this.revokedAt = Objects.requireNonNull(at, "at");
    }

    public boolean isActive()       { return revokedAt == null; }
    public AppUser getUser()        { return user; }
    public Role getRole()           { return role; }
    public Instant getRevokedAt()   { return revokedAt; }
    public String getRevokedBy()    { return revokedBy; }
}