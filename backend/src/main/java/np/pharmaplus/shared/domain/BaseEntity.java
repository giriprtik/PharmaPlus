package np.pharmaplus.shared.domain;

import jakarta.persistence.Column;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.Version;
import org.hibernate.Hibernate;
import org.hibernate.annotations.Nationalized;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;
import np.pharmaplus.shared.error.BusinessException;
import np.pharmaplus.shared.error.CommonErrors;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.Instant;
import java.util.Map;

/**
 * Columns every table has. Entities extend this; it is NOT a table itself
 * (@MappedSuperclass ~ an abstract base class EF maps into each derived table).
 *
 * Every table built from Step 3 on must include:
 *   id BIGINT IDENTITY, version INT, created_at DATETIME2(3), created_by NVARCHAR(100),
 *   updated_at DATETIME2(3), updated_by NVARCHAR(100)
 */
@MappedSuperclass
@EntityListeners(AuditingEntityListener.class)   // fills the four audit fields on save
public abstract class BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)   // SQL Server IDENTITY column
    private Long id;

    /**
     * Optimistic locking (~ EF [ConcurrencyCheck]). Hibernate adds
     * "WHERE version = ?" to every UPDATE; if someone else saved first, 0 rows
     * match and you get an OptimisticLockingFailureException -> HTTP 409.
     */
    @Version
    @Column(name = "version", nullable = false)
    private int version;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @CreatedBy
    @Nationalized   // NVARCHAR column (Hibernate assumes VARCHAR for String otherwise)
    @Column(name = "created_by", nullable = false, updatable = false, length = 100)
    private String createdBy;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @LastModifiedBy
    @Nationalized
    @Column(name = "updated_by", nullable = false, length = 100)
    private String updatedBy;

    public Long getId()           { return id; }
    public int getVersion()       { return version; }
    public Instant getCreatedAt() { return createdAt; }
    public String getCreatedBy()  { return createdBy; }
    public Instant getUpdatedAt() { return updatedAt; }
    public String getUpdatedBy()  { return updatedBy; }

    public boolean isNew() { return id == null; }

    /**
     * Optimistic locking for edits coming from a client: call this BEFORE changing anything.
     * Hibernate's @Version only compares with the version it just loaded; this compares with
     * the version the client last saw. Mismatch -> 409 CONCURRENT_MODIFICATION.
     */
    public void assertVersion(Integer expected) {
        if (expected == null || expected != version) {
            throw new BusinessException(CommonErrors.CONCURRENT_MODIFICATION,
                    "This record was changed by someone else. Reload it and try again.",
                    Map.of("currentVersion", version));
        }
    }

    /**
     * Two entities are equal when they are the same type with the same id.
     * Hibernate.getClass() unwraps lazy-loading proxies, so a proxy and the
     * real object compare equal. Unsaved entities (id == null) only equal themselves.
     */
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || Hibernate.getClass(this) != Hibernate.getClass(o)) return false;
        BaseEntity other = (BaseEntity) o;
        return id != null && id.equals(other.id);
    }

    @Override
    public int hashCode() {
        return Hibernate.getClass(this).hashCode();   // stable before and after save
    }
}