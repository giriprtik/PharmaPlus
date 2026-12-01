package np.pharmaplus.identity.internal;

import org.springframework.data.repository.Repository;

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
}