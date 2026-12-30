package com.socialhub.auth.repository;

import com.socialhub.auth.domain.UserRole;
import com.socialhub.auth.domain.UserRoleId;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface UserRoleRepository extends JpaRepository<UserRole, UserRoleId> {

    @Query("""
            select r.name from Role r, UserRole ur
            where ur.id.roleId = r.id and ur.id.userId = :userId
            order by r.name
            """)
    List<String> findRoleNamesByUserId(UUID userId);
}
