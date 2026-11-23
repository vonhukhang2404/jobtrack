package com.khang.jobtrack.service;

import com.khang.jobtrack.entity.Application;
import com.khang.jobtrack.entity.ApplicationStatus;
import com.khang.jobtrack.entity.Company;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** 応募一覧の検索・絞り込み・並べ替え */
class ApplicationSearchTest {

    final Application a = app("サクラシステム", "Javaエンジニア", ApplicationStatus.DOCUMENT, LocalDate.of(2026, 10, 1));
    final Application b = app("ナニワソフト", "システムエンジニア", ApplicationStatus.OFFER, null);
    final Application c = app("Mirai Data", "AI Engineer", ApplicationStatus.ENTRY, LocalDate.of(2026, 11, 1));
    final List<Application> all = List.of(a, b, c);

    @Test
    @DisplayName("キーワードは企業名・職種に含まれるか（大文字小文字は区別しない）")
    void keyword() {
        assertThat(ApplicationService.filter(all, "java", null, null)).containsExactly(a);
        assertThat(ApplicationService.filter(all, "エンジニア", null, null)).containsExactly(a, b);
        assertThat(ApplicationService.filter(all, "MIRAI", null, null)).containsExactly(c);
        assertThat(ApplicationService.filter(all, "  ", null, null)).containsExactly(a, b, c);
    }

    @Test
    @DisplayName("ステータスで絞り込む")
    void status() {
        assertThat(ApplicationService.filter(all, null, ApplicationStatus.OFFER, null)).containsExactly(b);
    }

    @Test
    @DisplayName("並べ替え：応募日（新しい順・未設定は最後）、企業名、ステータス")
    void sort() {
        assertThat(ApplicationService.filter(all, null, null, ApplicationService.Sort.APPLIED)).containsExactly(c, a, b);
        assertThat(ApplicationService.filter(all, null, null, ApplicationService.Sort.COMPANY)).containsExactly(c, a, b);
        assertThat(ApplicationService.filter(all, null, null, ApplicationService.Sort.STATUS)).containsExactly(c, a, b);
        assertThat(ApplicationService.filter(all, null, null, ApplicationService.Sort.NEW)).containsExactly(a, b, c);
    }

    @Test
    @DisplayName("バッジの色分けグループ")
    void statusGroup() {
        assertThat(ApplicationStatus.ENTRY.getGroup()).isEqualTo("todo");
        assertThat(ApplicationStatus.FINAL_INTERVIEW.getGroup()).isEqualTo("progress");
        assertThat(ApplicationStatus.OFFER.getGroup()).isEqualTo("offer");
        assertThat(ApplicationStatus.DECLINED.getGroup()).isEqualTo("closed");
    }

    private static Application app(String company, String position, ApplicationStatus status, LocalDate appliedAt) {
        Company co = new Company();
        co.setName(company);
        Application app = new Application();
        app.setCompany(co);
        app.setPosition(position);
        app.setStatus(status);
        app.setAppliedAt(appliedAt);
        return app;
    }
}
