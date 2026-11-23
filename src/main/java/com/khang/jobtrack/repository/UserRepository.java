package com.khang.jobtrack.repository;

import com.khang.jobtrack.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface UserRepository extends JpaRepository<User, Long> {

    Optional<User> findByEmail(String email);

    boolean existsByEmail(String email);

    /** 毎朝のリマインドメールの対象（メール確認済み・リマインド ON） */
    java.util.List<User> findByEmailVerifiedTrueAndReminderEnabledTrue();
}
