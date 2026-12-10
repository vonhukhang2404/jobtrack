package com.khang.jobtrack.service;

import com.khang.jobtrack.entity.Application;
import com.khang.jobtrack.entity.User;
import com.khang.jobtrack.repository.ApplicationRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

/**
 * 応募（企業 × 職種）。作るのは「メールを読む」から（MailSaveService）。
 * ここでは、面接・締切の手入力フォームで選ぶための一覧と、本人のものかの確認だけをする。
 */
@Service
public class ApplicationService {

    private final ApplicationRepository applicationRepository;

    public ApplicationService(ApplicationRepository applicationRepository) {
        this.applicationRepository = applicationRepository;
    }

    public List<Application> findAllByUser(User user) {
        return applicationRepository.findByCompanyUserIdOrderByCreatedAtDescIdDesc(user.getId());
    }

    /** 自分の応募だけ。ほかの人の ID なら 404（ID を変えて他人のデータを見られないように） */
    public Application findOwned(User user, Long id) {
        return applicationRepository.findByIdAndCompanyUserId(id, user.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }
}
