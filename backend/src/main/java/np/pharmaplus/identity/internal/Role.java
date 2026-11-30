package np.pharmaplus.identity.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.Table;
import np.pharmaplus.identity.api.IdentityLimits;
import np.pharmaplus.shared.domain.BaseEntity;
import org.hibernate.annotations.Nationalized;

import java.util.HashSet;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * A named bundle of permissions (e.g. BRANCH_MANAGER). Maps to dbo.role (V004).
 *
 * System roles (is_system = 1) are seeded by migrations; their permissions change only through
 * migrations. Editing custom roles comes later (role management UI) and will add methods here.
 */
@Entity
@Table(name = "role")
public class Role extends BaseEntity {

    @Column(name = "code", nullable = false, updatable = false, length = IdentityLimits.ROLE_CODE_MAX)
    private String code;

    @Nationalized
    @Column(name = "name", nullable = false, length = IdentityLimits.ROLE_NAME_MAX)
    private String name;

    @Column(name = "is_system", nullable = false, updatable = false)
    private boolean system;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    /**
     * The one justified collection in our entities: a role OWNS its permission set
     * (pure link table role_permission). Set, not List: no duplicates, and Hibernate handles
     * Sets of many-to-many far better than Lists. LAZY: loaded only when asked for.
     */
    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(name = "role_permission",
            joinColumns = @JoinColumn(name = "role_id"),
            inverseJoinColumns = @JoinColumn(name = "permission_id"))
    private Set<Permission> permissions = new HashSet<>();

    protected Role() { }   // for JPA; system roles come from migrations

    /** The permission codes this role grants. Call inside a transaction (lazy collection). */
    public Set<String> permissionCodes() {
        return permissions.stream().map(Permission::getCode).collect(Collectors.toUnmodifiableSet());
    }

    public String getCode()   { return code; }
    public String getName()   { return name; }
    public boolean isSystem() { return system; }
    public boolean isActive() { return active; }
}