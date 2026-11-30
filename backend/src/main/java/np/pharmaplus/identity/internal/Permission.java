package np.pharmaplus.identity.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import np.pharmaplus.identity.api.IdentityLimits;
import np.pharmaplus.shared.domain.BaseEntity;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.Nationalized;

/**
 * One action the code checks, e.g. "organization.branch.manage". Maps to dbo.permission (V004).
 *
 * A fixed catalog: rows are created ONLY by migrations, together with the code that checks them.
 * @Immutable: Hibernate never issues an UPDATE for this entity, and there is no public constructor.
 */
@Entity
@Immutable
@Table(name = "permission")
public class Permission extends BaseEntity {

    @Column(name = "code", nullable = false, updatable = false, length = IdentityLimits.PERMISSION_CODE_MAX)
    private String code;

    @Nationalized
    @Column(name = "description", nullable = false, updatable = false, length = IdentityLimits.PERMISSION_DESCRIPTION_MAX)
    private String description;

    protected Permission() { }   // for JPA only: permissions come from migrations

    public String getCode()        { return code; }
    public String getDescription() { return description; }
}