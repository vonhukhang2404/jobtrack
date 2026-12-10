package com.khang.jobtrack.inbox;

import com.khang.jobtrack.dto.MailSaveForm;
import com.khang.jobtrack.entity.Application;
import com.khang.jobtrack.entity.ApplicationStatus;
import com.khang.jobtrack.entity.Company;
import com.khang.jobtrack.entity.Interview;
import com.khang.jobtrack.entity.InterviewFormat;
import com.khang.jobtrack.entity.Task;
import com.khang.jobtrack.entity.User;
import com.khang.jobtrack.repository.ApplicationRepository;
import com.khang.jobtrack.repository.CompanyRepository;
import com.khang.jobtrack.repository.InterviewRepository;
import com.khang.jobtrack.repository.TaskRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalTime;

/**
 * メールの読み取り結果を登録する（確認画面で「登録」を押したとき）。
 *  - 企業：同じ名前があれば使う、なければ作る
 *  - 応募：同じ企業・同じ職種があれば使う、なければ「エントリー」で作る
 *  - 面接：同じ応募・同じ「何次」があれば日時を更新、なければ作る
 *  - 説明会・締切：タスクにする（同じ名前・同じ日があれば作らない）
 *  - 状況：チェックがあれば更新（選考を後ろに戻さない）
 * 途中で失敗したら全部取り消す。
 */
@Service
public class MailSaveService {

    /** 時刻が書いていない面接は 10:00 にする（あとで直せる） */
    static final LocalTime DEFAULT_TIME = LocalTime.of(10, 0);

    private final CompanyRepository companyRepository;
    private final ApplicationRepository applicationRepository;
    private final InterviewRepository interviewRepository;
    private final TaskRepository taskRepository;

    public MailSaveService(CompanyRepository companyRepository, ApplicationRepository applicationRepository,
                           InterviewRepository interviewRepository, TaskRepository taskRepository) {
        this.companyRepository = companyRepository;
        this.applicationRepository = applicationRepository;
        this.interviewRepository = interviewRepository;
        this.taskRepository = taskRepository;
    }

    public record SaveResult(Long applicationId, boolean companyCreated, int interviews, int tasks,
                             ApplicationStatus newStatus) {
    }

    @Transactional
    public SaveResult save(User user, MailSaveForm form) {
        String name = form.getCompany().trim();
        String position = form.getPosition().trim();

        Company company = companyRepository.findByUserIdAndName(user.getId(), name).orElse(null);
        boolean companyCreated = false;
        if (company == null) {
            company = new Company();
            company.setUser(user);
            company.setName(name);
            company.setMemo("（メールから登録）");
            companyRepository.save(company);
            companyCreated = true;
        }

        Application application = companyCreated ? null
                : applicationRepository.findFirstByCompanyIdAndPosition(company.getId(), position).orElse(null);
        if (application == null) {
            application = new Application();
            application.setCompany(company);
            application.setPosition(position);
            application.setStatus(ApplicationStatus.ENTRY);
            applicationRepository.save(application);
        }

        int interviews = 0;
        int tasks = 0;
        for (MailSaveForm.Item item : form.getItems()) {
            if (!item.isSelected()) {
                continue;
            }
            if (item.getType() == MailAnalysis.EventType.INTERVIEW) {
                saveInterview(application, item);
                interviews++;
            } else {
                String title = item.getTime() == null ? item.getTitle().trim()
                        : cut(item.getTitle().trim() + "（" + item.getTime() + "）", 100);
                if (!taskRepository.existsByApplicationIdAndTitleAndDueDate(application.getId(), title, item.getDate())) {
                    Task task = new Task();
                    task.setApplication(application);
                    task.setTitle(title);
                    task.setDueDate(item.getDate());
                    task.setDone(false);
                    taskRepository.save(task);
                    tasks++;
                }
            }
        }

        ApplicationStatus newStatus = null;
        if (form.isUpdateStatus() && form.getStatus() != null
                && shouldUpdate(application.getStatus(), form.getStatus())) {
            application.setStatus(form.getStatus());
            newStatus = form.getStatus();
        }
        return new SaveResult(application.getId(), companyCreated, interviews, tasks, newStatus);
    }

    /** 説明会の一覧から登録した結果。indexes は登録した説明会の番号（申込メールに使う） */
    public record SessionSaveResult(int sessions, int deadlines, java.util.List<Integer> indexes) {
    }

    /**
     * 選んだ説明会を登録する。1 つの説明会につき：
     *  - 企業（同じ名前があれば使う）と応募（その企業の応募があれば使う）
     *  - タスク「会社説明会（16:00・対面）」… 開催日
     *  - タスク「説明会の申込（締切 15:30）」… 申込締切の日（まだ過ぎていなければ）
     * 番号が範囲の外・重複は無視する。もう終わった説明会は登録しない。
     */
    @Transactional
    public SessionSaveResult saveSessions(User user, MailAnalysis analysis, java.util.List<Integer> picked,
                                          java.time.LocalDateTime now) {
        java.util.List<Integer> done = new java.util.ArrayList<>();
        int sessions = 0;
        int deadlines = 0;
        for (Integer i : new java.util.LinkedHashSet<>(picked)) {
            if (i == null || i < 0 || i >= analysis.sessions().size()) {
                continue;
            }
            MailAnalysis.Session s = analysis.sessions().get(i);
            if (s.date().isBefore(now.toLocalDate())) {
                continue;
            }
            Company company = companyRepository.findByUserIdAndName(user.getId(), s.company()).orElse(null);
            if (company == null) {
                company = new Company();
                company.setUser(user);
                company.setName(s.company());
                company.setMemo("（説明会の一覧から登録）");
                companyRepository.save(company);
            }
            Application application = applicationRepository.findFirstByCompanyIdOrderByIdAsc(company.getId()).orElse(null);
            if (application == null) {
                application = new Application();
                application.setCompany(company);
                application.setPosition(s.positions().isEmpty() ? "（職種未定）" : cut(s.positions(), 100));
                application.setStatus(ApplicationStatus.ENTRY);
                applicationRepository.save(application);
            }
            String format = "ONLINE".equals(s.format()) ? "・オンライン" : "OFFLINE".equals(s.format()) ? "・対面" : "";
            String title = "会社説明会" + (s.time() == null ? (format.isEmpty() ? "" : "（" + format.substring(1) + "）")
                    : "（" + s.time() + format + "）");
            if (addTask(application, title, s.date())) {
                sessions++;
            }
            java.time.LocalDateTime deadline = analysis.apply() == null ? null : analysis.apply().deadlineOf(s);
            if (deadline != null && now.isBefore(deadline)) {
                String dl = "説明会の申込" + (analysis.apply().time() == null ? "" : "（締切 " + analysis.apply().time() + "）");
                if (addTask(application, dl, deadline.toLocalDate())) {
                    deadlines++;
                }
            }
            done.add(i);
        }
        return new SessionSaveResult(sessions, deadlines, done);
    }

    /** 同じ名前・同じ日のタスクがなければ作る */
    private boolean addTask(Application application, String title, java.time.LocalDate due) {
        String t = cut(title, 100);
        if (taskRepository.existsByApplicationIdAndTitleAndDueDate(application.getId(), t, due)) {
            return false;
        }
        Task task = new Task();
        task.setApplication(application);
        task.setTitle(t);
        task.setDueDate(due);
        task.setDone(false);
        taskRepository.save(task);
        return true;
    }

    private void saveInterview(Application application, MailSaveForm.Item item) {
        Interview interview = interviewRepository.findByApplicationIdOrderByRoundAscIdAsc(application.getId())
                .stream().filter(i -> i.getRound() == item.getRound()).findFirst().orElse(null);
        if (interview == null) {
            interview = new Interview();
            interview.setApplication(application);
            interview.setRound(item.getRound());
        }
        interview.setScheduledAt(item.getDate().atTime(item.getTime() == null ? DEFAULT_TIME : item.getTime()));
        if ("OFFLINE".equals(item.getFormat())) {
            interview.setFormat(InterviewFormat.OFFLINE);
        } else if ("ONLINE".equals(item.getFormat())) {
            interview.setFormat(InterviewFormat.ONLINE);
        }
        interviewRepository.save(interview);
    }

    /**
     * 状況を更新するか。
     * - 内定・不合格・辞退は いつでも更新する（結果の連絡）
     * - それ以外は、今より先の段階のときだけ（古いメールを貼っても選考が戻らないように）
     * - 今が 内定・不合格・辞退 なら、結果の連絡以外では変えない
     */
    static boolean shouldUpdate(ApplicationStatus current, ApplicationStatus next) {
        if (current == next) {
            return false;
        }
        boolean nextIsResult = next == ApplicationStatus.OFFER || next == ApplicationStatus.REJECTED
                || next == ApplicationStatus.DECLINED;
        if (nextIsResult) {
            return true;
        }
        boolean currentIsResult = current == ApplicationStatus.OFFER || current == ApplicationStatus.REJECTED
                || current == ApplicationStatus.DECLINED;
        return !currentIsResult && next.ordinal() > current.ordinal();
    }

    private static String cut(String s, int max) {
        return s.length() > max ? s.substring(0, max) : s;
    }
}
