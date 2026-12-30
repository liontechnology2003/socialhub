package com.socialhub.group.repository;

import com.socialhub.group.domain.GroupMember;
import com.socialhub.group.domain.GroupMemberId;
import com.socialhub.group.domain.GroupRole;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/** Data access for {@link GroupMember} entities. */
@Repository
public interface GroupMemberRepository extends JpaRepository<GroupMember, GroupMemberId> {

    List<GroupMember> findByGroupId(UUID groupId);

    List<GroupMember> findByUserId(UUID userId);

    @Query(
            value = """
                SELECT m FROM GroupMember m
                WHERE m.groupId = :groupId AND m.userId = :userId
                """)
    Optional<GroupMember> findByGroupAndUser(
            @Param("groupId") UUID groupId, @Param("userId") UUID userId);

    boolean existsByGroupIdAndUserId(UUID groupId, UUID userId);

    @Query(
            value = """
                SELECT m FROM GroupMember m
                WHERE m.groupId = :groupId AND m.role = :role
                """)
    List<GroupMember> findByGroupAndRole(
            @Param("groupId") UUID groupId, @Param("role") GroupRole role);
}
