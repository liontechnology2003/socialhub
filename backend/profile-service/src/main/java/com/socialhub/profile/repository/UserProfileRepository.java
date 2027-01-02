package com.socialhub.profile.repository;

import com.socialhub.profile.domain.UserProfile;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserProfileRepository extends JpaRepository<UserProfile, UUID> {

    @Query("select p from UserProfile p where p.online = true and p.updatedAt < :threshold")
    List<UserProfile> findByOnlineTrueAndUpdatedAtBefore(Instant threshold);

    /**
     * Searches users by display name or username using pg_trgm:
     * ILIKE uses the trigram GIN indexes for substring matches, the {@code %} operator adds
     * fuzzy matches, and similarity ranks the results.
     */
    @Query(value = """
            SELECT * FROM user_profile
            WHERE display_name ILIKE :pattern ESCAPE '!'
               OR username ILIKE :pattern ESCAPE '!'
               OR display_name % :query
               OR username % :query
            ORDER BY GREATEST(similarity(display_name, :query), similarity(COALESCE(username, ''), :query)) DESC,
                     display_name ASC,
                     user_id ASC
            """, countQuery = """
            SELECT count(*) FROM user_profile
            WHERE display_name ILIKE :pattern ESCAPE '!'
               OR username ILIKE :pattern ESCAPE '!'
               OR display_name % :query
               OR username % :query
            """, nativeQuery = true)
    Page<UserProfile> searchByDisplayNameOrUsername(
            @Param("query") String query, @Param("pattern") String pattern, Pageable pageable);

    /** Portable fallback used on H2 in tests; PostgreSQL uses the trigram query above. */
    @Query("""
            select p from UserProfile p
            where locate(lower(:query), lower(p.displayName)) > 0
               or locate(lower(:query), lower(coalesce(p.username, ''))) > 0
            order by p.displayName asc, p.userId asc
            """)
    Page<UserProfile> searchByDisplayNameOrUsernameFallback(
            @Param("query") String query, Pageable pageable);
}
