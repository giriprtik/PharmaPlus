package np.pharmaplus.platform.internal;

import org.springframework.data.repository.Repository;

import java.util.List;
import java.util.Optional;

/** Only the methods SettingsService uses (standards §4: no inherited JpaRepository surface). */
interface AppSettingRepository extends Repository<AppSetting, Long> {

    Optional<AppSetting> findByKey(String key);

    List<AppSetting> findAll();

    AppSetting saveAndFlush(AppSetting setting);

    void delete(AppSetting setting);

    void flush();
}