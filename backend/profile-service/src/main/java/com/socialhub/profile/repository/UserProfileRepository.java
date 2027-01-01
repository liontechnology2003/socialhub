package com.socialhub.profile.repository;

import com.socialhub.profile.domain.UserProfile;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface UserProfileRepository extends JpaRepository<UserProfile, UUID> {

    @Query("select p from UserProfile p where p.online = true and p.updatedAt < :threshold")
    List<UserProfile> findByOnlineTrueAndUpdatedAtBefore(Instant threshold);

    /**
     * Searches users by display name or username using PostgreSQL trigram similarity.
     * Requires pg_trgm extension and GIN indexes on display_name and username.
     * Uses native query for PostgreSQL-specific similarity operator and function.
     */
    @Query(value = """
            SELECT * FROM user_profile
            WHERE display_name % :query
               OR username % :query
            ORDER BY GREATEST(similarity(display_name, :query), similarity(username, :query)) DESC
            """, nativeQuery = true)
    Page<UserProfile> searchByDisplayNameOrUsername(String query, Pageable pageable);

    /**
     * Fallback search using ILIKE when pg_trgm is not available (e.g., H2 in tests).
     */
    @Query("select p from UserProfile p where p.displayName ILIKE %:query% or p.username ILIKE %:query% order by p.displayName asc")
    Page<UserProfile> searchByDisplayNameOrUsernameFallback(String query, Pageable pageable);
}
