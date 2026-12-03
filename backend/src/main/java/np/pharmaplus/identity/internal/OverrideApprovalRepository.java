package np.pharmaplus.identity.internal;

import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

import java.time.Instant;

interface OverrideApprovalRepository extends Repository<OverrideApproval, Long> {

    OverrideApproval saveAndFlush(OverrideApproval approval);

    /** Single use, atomically: two parallel calls with the same token can't both get 1. */
    @Modifying
    @Query(value = """
            UPDATE override_approval
               SET consumed_at = :now, version = version + 1, updated_at = :now, updated_by = 'system'
             WHERE token_hash = :hash AND consumed_at IS NULL AND expires_at > :now
               AND action = :action AND target_ref = :targetRef
               AND location_id = :locationId AND requested_by_id = :requestedBy""", nativeQuery = true)
    int consume(@Param("hash") String hash, @Param("action") String action, @Param("targetRef") String targetRef,
                @Param("locationId") long locationId, @Param("requestedBy") long requestedBy, @Param("now") Instant now);
}