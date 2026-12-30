package com.socialhub.content.repository;

import com.socialhub.content.domain.PostMedia;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface PostMediaRepository extends JpaRepository<PostMedia, UUID> {

    List<PostMedia> findByPostIdOrderByPositionAsc(UUID postId);

    List<PostMedia> findByMediaId(UUID mediaId);

    @Modifying
    @Query("delete from PostMedia pm where pm.postId = :postId")
    void deleteAllByPostId(UUID postId);
}
