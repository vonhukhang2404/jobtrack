package com.khang.jobtrack.service;

import com.khang.jobtrack.dto.ApplicationForm;
import com.khang.jobtrack.entity.Application;
import com.khang.jobtrack.entity.User;
import com.khang.jobtrack.repository.ApplicationRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import com.khang.jobtrack.entity.ApplicationStatus;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;

@Service
public class ApplicationService {
    private final ApplicationRepository applicationRepository;
    private final CompanyService companyService;

    public ApplicationService(ApplicationRepository applicationRepository, CompanyService companyService) {
        this.applicationRepository = applicationRepository;
        this.companyService = companyService;
    }

    public List<Application> findAllByUser(User user) {
        return applicationRepository.findByCompanyUserIdOrderByCreatedAtDescIdDesc(user.getId());
    }

    /** 並べ方 */
    public enum Sort { NEW, APPLIED, COMPANY, STATUS }

    /**
     * 応募一覧の検索・絞り込み・並べ替え。
     * 1人あたりの件数は多くても数百件なので、DB から全件読んでから Java で絞り込む（SQL を増やさず、テストしやすい）。
     *
     * @param q      企業名・職種に含まれる文字（大文字小文字は区別しない）。空なら全部
     * @param status ステータス。null なら全部
     */
    public List<Application> search(User user, String q, ApplicationStatus status, Sort sort) {
        return filter(findAllByUser(user), q, status, sort);
    }

    public static List<Application> filter(List<Application> all, String q, ApplicationStatus status, Sort sort) {
        String keyword = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
        Comparator<Application> order = switch (sort == null ? Sort.NEW : sort) {
            case NEW -> Comparator.comparing((Application a) -> 0);   // DB の順（新しい順）のまま
            case APPLIED -> Comparator.comparing(Application::getAppliedAt, Comparator.nullsLast(Comparator.reverseOrder()));
            case COMPANY -> Comparator.comparing((Application a) -> a.getCompany().getName());
            case STATUS -> Comparator.comparing(Application::getStatus);
        };
        return all.stream()
                .filter(a -> status == null || a.getStatus() == status)
                .filter(a -> keyword.isEmpty()
                        || a.getCompany().getName().toLowerCase(Locale.ROOT).contains(keyword)
                        || a.getPosition().toLowerCase(Locale.ROOT).contains(keyword))
                .sorted(order)
                .toList();
    }

    public Application findOwned(User user, Long id) {
        return applicationRepository.findByIdAndCompanyUserId(id, user.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    public void create(User user, ApplicationForm form) {
        Application application = new Application();

        application.setCompany(companyService.findOwned(user, form.getCompanyId()));
        application.setPosition(form.getPosition());
        application.setStatus(form.getStatus());
        application.setAppliedAt(form.getAppliedAt());
        application.setJdText(form.getJdText());

        applicationRepository.save(application);
    }

    public void update(User user, Long id, ApplicationForm form) {
        Application application = findOwned(user, id);

        application.setCompany(companyService.findOwned(user, form.getCompanyId()));
        application.setPosition(form.getPosition());
        application.setStatus(form.getStatus());
        application.setAppliedAt(form.getAppliedAt());
        application.setJdText(form.getJdText());

        applicationRepository.save(application);
    }

    public void delete(User user, Long id) {
        Application application = findOwned(user, id);

        applicationRepository.delete(application);
    }
}
