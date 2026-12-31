package com.socialhub.auth.repository;

import com.socialhub.auth.domain.AuthUser;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface AuthUserRepository extends JpaRepository<AuthUser, UUID> {

    boolean existsByNormalizedEmail(String normalizedEmail);

    boolean existsByNormalizedEmailAndIdNot(String normalizedEmail, UUID id);

    boolean existsByNormalizedUsername(String normalizedUsername);

    boolean existsByNormalizedUsernameAndIdNot(String normalizedUsername, UUID id);

    Optional<AuthUser> findByNormalizedUsername(String normalizedUsername);

    @Query("select u from AuthUser u where u.normalizedEmail = :identifier or u.normalizedUsername = :identifier")
    Optional<AuthUser> findByIdentifier(String identifier);
}
