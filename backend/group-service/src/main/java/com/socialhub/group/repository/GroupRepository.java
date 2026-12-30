package com.socialhub.group.repository;

import com.socialhub.group.domain.Group;
import com.socialhub.group.domain.GroupVisibility;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

/** Data access for {@link Group} entities. */
@Repository
public interface GroupRepository extends JpaRepository<Group, UUID> {

    List<Group> findByOwnerId(UUID ownerId);

    List<Group> findByVisibility(GroupVisibility visibility);

    @Query(
            value = """
                SELECT g FROM Group g
                WHERE g.visibility = :visibility
                  AND g.ownerId <> :userId
                ORDER BY g.createdAt DESC
                """)
    List<Group> findPublicGroupsNotOwnedBy(
            @Param("visibility") GroupVisibility visibility,
            @Param("userId") UUID userId);

    @Query(
            value = """
                SELECT g FROM Group g
                WHERE g.id IN (
                    SELECT m.groupId FROM GroupMember m WHERE m.userId = :userId
                )
                ORDER BY g.updatedAt DESC
                """)
    List<Group> findByMember(@Param("userId") UUID userId);

    boolean existsByNameAndOwnerId(String name, UUID ownerId);

    Optional<Group> findByIdAndOwnerId(UUID id, UUID ownerId);
}
