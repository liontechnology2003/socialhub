package com.socialhub.socialgraph.repository;

import com.socialhub.socialgraph.domain.UserBlock;
import com.socialhub.socialgraph.domain.UserBlockId;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface UserBlockRepository extends JpaRepository<UserBlock, UserBlockId> {

    boolean existsByBlockerIdAndBlockedId(UUID blockerId, UUID blockedId);

    @Query("""
            select count(b) from UserBlock b
            where (b.blockerId = :first and b.blockedId = :second)
               or (b.blockerId = :second and b.blockedId = :first)
            """)
    long countBetween(UUID first, UUID second);

    List<UserBlock> findByBlockerIdOrderByCreatedAtDesc(UUID blockerId);
}
