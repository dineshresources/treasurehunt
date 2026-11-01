package com.treasurehunt.treasurehunt.repository;

import com.treasurehunt.treasurehunt.model.AppUser;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Optional;

public interface AppUserRepository extends JpaRepository<AppUser, Long> {
    Optional<AppUser> findByUsername(String username);
    boolean existsByUsername(String username);

    @Transactional
    @Modifying(clearAutomatically = true)
    @Query("UPDATE AppUser u SET u.lastActive = :now WHERE u.username = :username")
    int touch(@Param("username") String username, @Param("now") LocalDateTime now);
}