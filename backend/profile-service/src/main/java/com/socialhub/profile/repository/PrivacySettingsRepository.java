package com.socialhub.profile.repository;

import com.socialhub.profile.domain.PrivacySettings;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PrivacySettingsRepository extends JpaRepository<PrivacySettings, UUID> {}
