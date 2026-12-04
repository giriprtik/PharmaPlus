package np.pharmaplus.platform.internal;

import org.springframework.data.repository.Repository;

import java.util.Optional;

interface BsCalendarYearRepository extends Repository<BsCalendarYear, Long> {

    Optional<BsCalendarYear> findByBsYear(Short bsYear);

    BsCalendarYear saveAndFlush(BsCalendarYear year);
}