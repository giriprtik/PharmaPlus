package np.pharmaplus.identity.internal;

import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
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
}