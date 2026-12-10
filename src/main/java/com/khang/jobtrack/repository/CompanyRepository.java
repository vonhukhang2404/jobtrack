package com.khang.jobtrack.repository;

import com.khang.jobtrack.entity.Company;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface CompanyRepository extends JpaRepository<Company, Long> {

    // メールから登録：同じ名前の企業がすでにあれば、それを使う
    Optional<Company> findByUserIdAndName(Long userId, String name);
}
