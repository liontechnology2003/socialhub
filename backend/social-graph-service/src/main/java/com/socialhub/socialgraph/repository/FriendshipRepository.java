package com.socialhub.socialgraph.repository;

import com.socialhub.socialgraph.domain.Friendship;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface FriendshipRepository extends JpaRepository<Friendship, UUID> {

    Optional<Friendship> findByUserLowIdAndUserHighId(UUID userLowId, UUID userHighId);

    @Query("select f from Friendship f where f.userLowId = :userId or f.userHighId = :userId order by f.createdAt desc")
    List<Friendship> findAllForUser(UUID userId);
}
