package np.pharmaplus.identity.internal;

import org.springframework.data.repository.Repository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;


/** No delete methods: users are deactivated, never deleted (DENY DELETE in V004). */
interface AppUserRepository extends Repository<AppUser, Long> {

    AppUser saveAndFlush(AppUser user);

    Optional<AppUser> findById(Long id);

    /** Pass a NORMALISED username (AppUser.normalizeUsername). */
    Optional<AppUser> findByUsername(String username);

    boolean existsByUsername(String username);

    /** Used by the first-admin bootstrap (File 12): only when there are no users at all. */
    long count();

    java.util.List<AppUser> findAllByOrderByUsernameAsc();

    /**
     * One failed login, atomically (parallel attempts are all counted).
     * Skips unknown, inactive and currently-locked users. At maxAttempts: lock and reset the count.
     * SQL Server evaluates every CASE against the row's values BEFORE the update.
     */
        @Modifying
        @Query(value = """
                UPDATE app_user SET
                    failed_login_count = CASE WHEN failed_login_count + 1 >= :maxAttempts THEN 0 ELSE failed_login_count + 1 END,
                    locked_until       = CASE WHEN failed_login_count + 1 >= :maxAttempts THEN :lockedUntil ELSE locked_until END,
                    version = version + 1, updated_at = :now, updated_by = 'system'
                WHERE username = :username AND is_active = 1 AND (locked_until IS NULL OR locked_until <= :now)
                """, nativeQuery = true)
        int recordFailedLogin(@Param("username") String username, @Param("now") Instant now,
                              @Param("maxAttempts") int maxAttempts, @Param("lockedUntil") Instant lockedUntil);
    
        /** Successful login: clear failures and lock, remember when. */
        @Modifying
        @Query(value = """
                UPDATE app_user SET
                    failed_login_count = 0, locked_until = NULL, last_login_at = :now,
                    version = version + 1, updated_at = :now, updated_by = :username
                WHERE id = :id
                """, nativeQuery = true)
        int recordSuccessfulLogin(@Param("id") Long id, @Param("username") String username, @Param("now") Instant now);
}