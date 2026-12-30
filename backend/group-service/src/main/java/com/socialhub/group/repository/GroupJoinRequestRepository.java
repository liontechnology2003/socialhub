package com.socialhub.group.repository;

import com.socialhub.group.domain.GroupJoinRequest;
import com.socialhub.group.domain.JoinRequestStatus;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/** Data access for {@link GroupJoinRequest} entities. */
@Repository
public interface GroupJoinRequestRepository extends JpaRepository<GroupJoinRequest, UUID> {

    List<GroupJoinRequest> findByGroupId(UUID groupId);

    List<GroupJoinRequest> findByUserId(UUID userId);

    @Query(
            value = """
                SELECT r FROM GroupJoinRequest r
                WHERE r.groupId = :groupId AND r.userId = :userId
                """)
    Optional<GroupJoinRequest> findByGroupAndUser(
            @Param("groupId") UUID groupId, @Param("userId") UUID userId);

    List<GroupJoinRequest> findByGroupIdAndStatus(
            UUID groupId, JoinRequestStatus status);
}
