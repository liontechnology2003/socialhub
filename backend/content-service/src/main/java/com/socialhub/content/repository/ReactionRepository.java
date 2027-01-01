package com.socialhub.content.repository;

import com.socialhub.content.domain.Reaction;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface ReactionRepository extends JpaRepository<Reaction, UUID> {

    Optional<Reaction> findByPostIdAndUserId(UUID postId, UUID userId);

    List<Reaction> findByPostId(UUID postId);

    long countByPostId(UUID postId);

    @Modifying
    @Query("delete from Reaction r where r.postId = :postId")
    void deleteAllByPostId(UUID postId);
}
