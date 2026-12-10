package com.khang.jobtrack.service;

import com.khang.jobtrack.dto.InterviewForm;
import com.khang.jobtrack.entity.Interview;
import com.khang.jobtrack.entity.User;
import com.khang.jobtrack.repository.InterviewRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class InterviewService {

    /** 面接の長さ（カレンダーに入れるときに使う。終わりの時刻は登録しないので 1 時間とみなす） */
    public static final java.time.Duration DURATION = java.time.Duration.ofHours(1);
    private final InterviewRepository interviewRepository;
    private final ApplicationService applicationService;

    public InterviewService(InterviewRepository interviewRepository, ApplicationService applicationService) {
        this.interviewRepository = interviewRepository;
        this.applicationService = applicationService;
    }

    public List<Interview> findAllByUser(User user) {
        return interviewRepository.findByApplicationCompanyUserIdOrderByScheduledAtDescIdDesc(user.getId());
    }

    public List<Interview> findUpcoming(User user, LocalDateTime from) {
        return interviewRepository
                .findByApplicationCompanyUserIdAndScheduledAtGreaterThanEqualOrderByScheduledAtAscIdAsc(user.getId(), from);
    }

    /** 応募の詳細画面用（application は findOwned で本人のものと確認済み） */
    public List<Interview> findByApplication(com.khang.jobtrack.entity.Application application) {
        return interviewRepository.findByApplicationIdOrderByRoundAscIdAsc(application.getId());
    }

    public Interview findOwned(User user, Long id) {
        return interviewRepository.findByIdAndApplicationCompanyUserId(id, user.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    // 同じ応募の同じ回が既にあるか（他人の応募IDなら先に404にして、存在を漏らさない）
    public boolean isRoundTaken(User user, Long applicationId, int round) {
        applicationService.findOwned(user, applicationId);
        return interviewRepository.existsByApplicationIdAndRound(applicationId, round);
    }

    public boolean isRoundTakenByOther(User user, Long applicationId, int round, Long id) {
        applicationService.findOwned(user, applicationId);
        return interviewRepository.existsByApplicationIdAndRoundAndIdNot(applicationId, round, id);
    }

    public void create(User user, InterviewForm form) {
        Interview interview = new Interview();
        applyForm(user, interview, form);
        interviewRepository.save(interview);
    }

    public void update(User user, Long id, InterviewForm form) {
        Interview interview = findOwned(user, id);
        applyForm(user, interview, form);
        interviewRepository.save(interview);
    }

    public void delete(User user, Long id) {
        Interview interview = findOwned(user, id);
        interviewRepository.delete(interview);
    }

    // フォームの値をエンティティにコピー（応募IDは所有者を確認してから使う）
    private void applyForm(User user, Interview interview, InterviewForm form) {
        interview.setApplication(applicationService.findOwned(user, form.getApplicationId()));
        interview.setRound(form.getRound());
        interview.setScheduledAt(form.getScheduledAt());
        interview.setFormat(form.getFormat());
        interview.setResult(form.getResult());
        interview.setNotes(form.getNotes());
    }
}
