package com.socialhub.content.repository;

import com.socialhub.content.domain.Comment;
import com.socialhub.content.domain.CommentStatus;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface CommentRepository extends JpaRepository<Comment, UUID> {

    List<Comment> findByPostIdAndStatusOrderByCreatedAtAscIdAsc(UUID postId, CommentStatus status);

    long countByPostIdAndStatus(UUID postId, CommentStatus status);

    @Modifying
    @Query("delete from Comment c where c.postId = :postId")
    void deleteAllByPostId(UUID postId);
}
