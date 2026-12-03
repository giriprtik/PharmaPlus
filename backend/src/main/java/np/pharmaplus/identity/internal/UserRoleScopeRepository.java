package np.pharmaplus.identity.internal;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import org.springframework.data.repository.query.Param;
import java.util.List;

interface UserRoleScopeRepository extends Repository<UserRoleScope, Long> {

    UserRoleScope saveAndFlush(UserRoleScope grant);

    /**
     * Everything a user may do, and where, in ONE query: active grants, their (active) roles,
     * and those roles' permissions. "join fetch" loads the lazy role + permissions in the same
     * SQL instead of one extra query per grant (the N+1 problem).
     */
    @Query("""
            select g from UserRoleScope g
            join fetch g.role r
            left join fetch r.permissions
            where g.user.id = :userId
              and g.revokedAt is null
              and r.active = true
            """)
    List<UserRoleScope> findActiveGrantsWithPermissions(@Param("userId") Long userId);

    /** Every active grant with its role (one query; for user lists). */
    @Query("select g from UserRoleScope g join fetch g.role join fetch g.user where g.revokedAt is null")
    java.util.List<UserRoleScope> findAllActiveWithRoles();

    /**
     * Active users OTHER than excludedUserId holding an active GLOBAL SYSTEM_ADMIN grant.
     * UPDLOCK + HOLDLOCK: two admins revoking each other at the same moment can't both succeed (ADR-017 R7).
     * Must run inside the caller's transaction.
     */
        @Query(value = """
            SELECT COUNT(*) FROM user_role_scope g WITH (UPDLOCK, HOLDLOCK)
            JOIN role r ON r.id = g.role_id
            JOIN app_user u ON u.id = g.user_id
            WHERE r.code = 'SYSTEM_ADMIN' AND g.revoked_at IS NULL AND u.is_active = 1
              AND g.company_id IS NULL AND g.branch_id IS NULL AND g.location_id IS NULL
              AND g.user_id <> :excludedUserId""", nativeQuery = true)
    int countOtherActiveGlobalAdmins(@Param("excludedUserId") long excludedUserId);
}