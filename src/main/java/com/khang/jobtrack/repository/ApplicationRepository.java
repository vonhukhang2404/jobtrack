package com.khang.jobtrack.repository;

import com.khang.jobtrack.entity.Application;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ApplicationRepository extends JpaRepository<Application, Long> {

    @EntityGraph(attributePaths = "company")
    List<Application> findByCompanyUserIdOrderByCreatedAtDescIdDesc(Long userId);

    // company も一緒に取得（企業名を表示するため）
    @EntityGraph(attributePaths = "company")
    Optional<Application> findByIdAndCompanyUserId(Long id, Long userId);

    // メールから登録：同じ企業・同じ職種の応募がすでにあれば、それを使う
    Optional<Application> findFirstByCompanyIdAndPosition(Long companyId, String position);

    // 説明会の一覧から登録：その企業の応募がすでにあれば、最初のものを使う
    Optional<Application> findFirstByCompanyIdOrderByIdAsc(Long companyId);

}