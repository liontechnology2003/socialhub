package com.socialhub.content.repository;

import com.socialhub.content.domain.Post;
import com.socialhub.content.domain.PostStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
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
}
