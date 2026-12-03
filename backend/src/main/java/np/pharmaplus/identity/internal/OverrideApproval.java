package np.pharmaplus.identity.internal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import np.pharmaplus.identity.api.OverrideAction;
import np.pharmaplus.shared.domain.BaseEntity;
import org.hibernate.annotations.Nationalized;

import java.time.Instant;

/** One supervisor approval. Created by OverrideService; consumed by an atomic UPDATE in the repository. */
@Entity
@Table(name = "override_approval")
class OverrideApproval extends BaseEntity {

    @Column(name = "token_hash", nullable = false, length = 64)
    private String tokenHash;

    @Enumerated(EnumType.STRING)
    @Column(name = "action", nullable = false, length = 40)
    private OverrideAction action;

    @Nationalized
    @Column(name = "target_ref", nullable = false, length = 100)
    private String targetRef;

    @Column(name = "location_id", nullable = false)
    private Long locationId;

    @Column(name = "requested_by_id", nullable = false)
    private Long requestedById;

    @Column(name = "approved_by_id", nullable = false)
    private Long approvedById;

    @Nationalized
    @Column(name = "reason", length = 500)
    private String reason;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "consumed_at")
    private Instant consumedAt;

    protected OverrideApproval() {
    }

    OverrideApproval(String tokenHash, OverrideAction action, String targetRef, Long locationId,
                     Long requestedById, Long approvedById, String reason, Instant expiresAt) {
        this.tokenHash = tokenHash;
        this.action = action;
        this.targetRef = targetRef;
        this.locationId = locationId;
        this.requestedById = requestedById;
        this.approvedById = approvedById;
        this.reason = reason;
        this.expiresAt = expiresAt;
    }
}