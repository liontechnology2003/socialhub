package com.socialhub.content.repository;

import com.socialhub.content.domain.PostShare;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface PostShareRepository extends JpaRepository<PostShare, UUID> {

    @Query("select count(s) from PostShare s where s.originalPostId = :postId")
    long countByOriginalPostId(UUID postId);

    @Modifying
    @Query("delete from PostShare s where s.originalPostId = :postId")
    void deleteAllByOriginalPostId(UUID postId);
}
