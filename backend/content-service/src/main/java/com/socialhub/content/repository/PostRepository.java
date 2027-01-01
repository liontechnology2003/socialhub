package com.socialhub.content.repository;

import com.socialhub.content.domain.Post;
import com.socialhub.content.domain.PostStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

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
     * Full-text search on posts using PostgreSQL tsvector.
     * Filters by visibility: only PUBLIC posts or posts the user can see.
     * Returns results ordered by relevance (ts_rank) then recency.
     * Uses native query for PostgreSQL-specific tsvector operations.
     */
    @Query(value = """
            SELECT * FROM post
            WHERE search_vector @@ plainto_tsquery('english', :query)
              AND status = 'PUBLISHED'
              AND (audience = 'PUBLIC'
                   OR author_id = :userId
                   OR author_id IN (SELECT friend_id FROM friendship WHERE user_id = :userId)
                   OR author_id IN (SELECT follower_id FROM follow WHERE followee_id = :userId AND status = 'ACTIVE'))
            ORDER BY ts_rank(to_tsvector('english', search_vector), plainto_tsquery('english', :query)) DESC, created_at DESC
            """, nativeQuery = true)
    Page<Post> searchPublishedPosts(String query, UUID userId, Pageable pageable);

    /**
     * Fallback search using ILIKE when full-text search is not available (e.g., H2 in tests).
     * Simplified for H2: just searches public posts by body text.
     * Visibility filtering is handled by the PostgreSQL full-text search in production.
     */
    @Query("""
            select p from Post p
            where p.body ILIKE %:query%
              and p.status = 'PUBLISHED'
              and p.audience = 'PUBLIC'
            order by p.createdAt desc
            """)
    Page<Post> searchPublishedPostsFallback(String query, UUID userId, Pageable pageable);
}
