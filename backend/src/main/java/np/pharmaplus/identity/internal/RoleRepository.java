package np.pharmaplus.identity.internal;

import org.springframework.data.repository.Repository;

import java.util.Optional;

interface RoleRepository extends Repository<Role, Long> {

    Optional<Role> findByCode(String code);
}