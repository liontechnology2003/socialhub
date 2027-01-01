package com.socialhub.profile.repository;

import com.socialhub.profile.domain.UserProfile;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface UserProfileRepository extends JpaRepository<UserProfile, UUID> {

    @Query("select p from UserProfile p where p.online = true and p.updatedAt < :threshold")
    List<UserProfile> findByOnlineTrueAndUpdatedAtBefore(Instant threshold);
}
