package com.khang.jobtrack.repository;

import com.khang.jobtrack.entity.TokenType;
import com.khang.jobtrack.entity.UserToken;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDateTime;
import java.util.Optional;

public interface UserTokenRepository extends JpaRepository<UserToken, Long> {

    @EntityGraph(attributePaths = "user")
    Optional<UserToken> findByTokenHashAndType(String tokenHash, TokenType type);

    /** 直近に同じ種類のリンクを送ったか（メールの連続送信を防ぐ） */
    boolean existsByUserIdAndTypeAndCreatedAtAfter(Long userId, TokenType type, LocalDateTime after);

    /** 同じ種類の、まだ使っていないリンクをすべて無効にする（新しいリンクだけを有効にする） */
    @Modifying
    @Query("update UserToken t set t.usedAt = :now where t.user.id = :userId and t.type = :type and t.usedAt is null")
    int invalidateAll(Long userId, TokenType type, LocalDateTime now);
}
