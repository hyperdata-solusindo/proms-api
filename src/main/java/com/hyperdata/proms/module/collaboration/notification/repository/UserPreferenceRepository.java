package com.hyperdata.proms.module.collaboration.notification.repository;

import com.hyperdata.proms.module.collaboration.notification.entity.UserPreference;
import com.hyperdata.proms.module.collaboration.notification.entity.UserPreferenceId;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserPreferenceRepository extends JpaRepository<UserPreference, UserPreferenceId> {
}
