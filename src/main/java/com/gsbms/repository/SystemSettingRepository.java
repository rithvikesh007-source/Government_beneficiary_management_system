package com.gsbms.repository;

import com.gsbms.entity.SystemSetting;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

/** Administrative configuration values, keyed by name. */
@Repository
public interface SystemSettingRepository extends JpaRepository<SystemSetting, String> {

    List<SystemSetting> findAllByOrderBySettingKeyAsc();
}