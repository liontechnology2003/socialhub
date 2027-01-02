package com.socialhub.content.repository;

import com.socialhub.content.domain.Post;
import com.socialhub.content.domain.PostStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PostRepository extends JpaRepository<Post, UUID> {

    @Query("""
            select p from Post p
            where p.authorId = :authorId and p.status = :status
            order by p.createdAt desc, p.id desc
            """)
    List<Post> findFirstPageByAuthor(UUID authorId, PostStatus status, Pageable pageable);

    @Query("""
            select p from Post p
            where p.authorId = :authorId and p.status = :status
              and (p.createdAt < :beforeCreatedAt
                   or (p.createdAt = :beforeCreatedAt and p.id < :beforeId))
            order by p.createdAt desc, p.id desc
            """)
    List<Post> findPageByAuthorBefore(
            UUID authorId,
            PostStatus status,
            Instant beforeCreatedAt,
            UUID beforeId,
            Pageable pageable);

    /**
     * PostgreSQL full-text search first page. Visibility (blocks, private accounts, audience)
     * is applied by the service after loading the candidate rows.
     */
    @Query(value = """
            SELECT p.id AS id,
                   p.created_at AS createdAt,
                   CAST(ts_rank(p.search_vector, plainto_tsquery('english', :query)) AS double precision) AS relevance
            FROM post p
            WHERE p.status = 'PUBLISHED'
              AND p.search_vector @@ plainto_tsquery('english', :query)
            ORDER BY relevance DESC, p.created_at DESC, p.id DESC
            LIMIT :limit
            """, nativeQuery = true)
    List<PostSearchHit> searchFullTextFirst(@Param("query") String query, @Param("limit") int limit);

    /** PostgreSQL full-text search following the last returned hit using a keyset cursor. */
    @Query(value = """
            SELECT p.id AS id,
                   p.created_at AS createdAt,
                   CAST(ts_rank(p.search_vector, plainto_tsquery('english', :query)) AS double precision) AS relevance
            FROM post p
            WHERE p.status = 'PUBLISHED'
              AND p.search_vector @@ plainto_tsquery('english', :query)
              AND (CAST(ts_rank(p.search_vector, plainto_tsquery('english', :query)) AS double precision),
                   p.created_at,
                   p.id)
                  < (CAST(:afterRelevance AS double precision),
                     CAST(:afterCreatedAt AS timestamptz),
                     CAST(:afterId AS uuid))
            ORDER BY relevance DESC, p.created_at DESC, p.id DESC
            LIMIT :limit
            """, nativeQuery = true)
    List<PostSearchHit> searchFullTextAfter(
            @Param("query") String query,
            @Param("afterRelevance") double afterRelevance,
            @Param("afterCreatedAt") Instant afterCreatedAt,
            @Param("afterId") UUID afterId,
            @Param("limit") int limit);

    /** Portable fallback used on H2 in tests; PostgreSQL uses the tsvector queries above. */
    @Query("""
            select p from Post p
            where p.status = :status
              and locate(lower(:query), lower(coalesce(p.body, ''))) > 0
            order by p.createdAt desc, p.id desc
            """)
    List<Post> searchFallbackFirst(
            @Param("query") String query,
            @Param("status") PostStatus status,
            Pageable pageable);

    @Query("""
            select p from Post p
            where p.status = :status
              and locate(lower(:query), lower(coalesce(p.body, ''))) > 0
              and (p.createdAt < :beforeCreatedAt
                   or (p.createdAt = :beforeCreatedAt and p.id < :beforeId))
            order by p.createdAt desc, p.id desc
            """)
    List<Post> searchFallbackAfter(
            @Param("query") String query,
            @Param("status") PostStatus status,
            @Param("beforeCreatedAt") Instant beforeCreatedAt,
            @Param("beforeId") UUID beforeId,
            Pageable pageable);

    /** Projection for ranked PostgreSQL search candidates. */
    interface PostSearchHit {
        UUID getId();

        Instant getCreatedAt();

        Double getRelevance();
    }
}
