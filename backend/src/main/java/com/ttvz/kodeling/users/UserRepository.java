package com.ttvz.kodeling.users;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {
    Optional<User> findByAuthSubject(String authSubject);

    @Modifying
    @Query(value = """
        INSERT INTO users (auth_subject, email, display_name)
        VALUES (:authSubject, :email, :displayName)
        ON CONFLICT (auth_subject) DO NOTHING
        """, nativeQuery = true)
    int insertIfAbsent(
        @Param("authSubject") String authSubject,
        @Param("email") String email,
        @Param("displayName") String displayName
    );

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<User> findLockedById(UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<User> findLockedByAuthSubject(String authSubject);
}
