package com.khang.jobtrack.controller;

import com.khang.jobtrack.ai.AiException;
import com.khang.jobtrack.common.LocalizedError;
import com.khang.jobtrack.dto.MailSaveForm;
import com.khang.jobtrack.entity.ApplicationStatus;
import com.khang.jobtrack.entity.User;
import com.khang.jobtrack.importer.DocumentReadException;
import com.khang.jobtrack.importer.SourceTextReader;
import com.khang.jobtrack.inbox.ApplyMail;
import com.khang.jobtrack.inbox.InboxSamples;
import com.khang.jobtrack.inbox.SessionCheck;
import com.khang.jobtrack.dto.SessionSaveForm;
import com.khang.jobtrack.service.StudentProfileService;
import com.khang.jobtrack.inbox.MailAnalysis;
import com.khang.jobtrack.inbox.MailAnalysisService;
import com.khang.jobtrack.inbox.MailSaveService;
import com.khang.jobtrack.inbox.ReplyDraft;
import com.khang.jobtrack.inbox.ReplyIntent;
import com.khang.jobtrack.inbox.ReplyService;
import com.khang.jobtrack.service.UserService;
import com.khang.jobtrack.validation.InputLimits;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.Serializable;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * メールを貼るだけ（受信箱）
 *   GET  /inbox          メールを貼る・ファイルを選ぶ・例のメールで試す
 *   POST /inbox          AI で読む → 結果画面へ（もう一度押しても AI を使わないように、結果はセッションに置いてリダイレクト）
 *   GET  /inbox/result   読んだ結果（要約・すること・むずかしい言葉）＋ 登録フォーム ＋ 返信を作る
 *   POST /inbox/save     確認した内容を登録（企業・応募・面接・タスク・状況）
 *   POST /inbox/sessions 説明会の一覧から、選んだものを登録（説明会・申込締切）→ 申込メール
 *   POST /inbox/reply    返信メールの下書きを作る
 *   POST /inbox/clear    結果を消して、次のメールへ
 */
@Controller
@RequestMapping("/inbox")
public class InboxController {

    static final String SESSION_KEY = "jt.inbox";

    /** セッションに置く（セッションは DB に保存されるので Serializable） */
    record State(String text, MailAnalysis analysis, Long savedApplicationId,
                 List<Integer> appliedSessions, String place) implements Serializable {

        State(String text, MailAnalysis analysis) {
            this(text, analysis, null, List.of(), "SCHOOL");
        }
    }

    private final UserService userService;
    private final SourceTextReader sourceTextReader;
    private final MailAnalysisService mailAnalysisService;
    private final MailSaveService mailSaveService;
    private final ReplyService replyService;
    private final MessageSource messageSource;
    private final StudentProfileService studentProfileService;
    private final Clock clock;

    public InboxController(UserService userService, SourceTextReader sourceTextReader,
                           MailAnalysisService mailAnalysisService, MailSaveService mailSaveService,
                           ReplyService replyService, MessageSource messageSource,
                           StudentProfileService studentProfileService, Clock clock) {
        this.studentProfileService = studentProfileService;
        this.clock = clock;
        this.userService = userService;
        this.sourceTextReader = sourceTextReader;
        this.mailAnalysisService = mailAnalysisService;
        this.mailSaveService = mailSaveService;
        this.replyService = replyService;
        this.messageSource = messageSource;
    }

    @GetMapping
    public String show(Model model) {
        addPasteModel(model);
        return "inbox/index";
    }

    @PostMapping
    public String read(@AuthenticationPrincipal UserDetails userDetails,
                       @RequestParam(required = false) MultipartFile file,
                       @RequestParam(required = false) String text,
                       HttpSession session, Model model) {
        User user = userService.findByEmail(userDetails.getUsername());
        try {
            String source = sourceTextReader.read(file, text);
            MailAnalysis analysis = mailAnalysisService.analyze(user, source, LocalDate.now());
            session.setAttribute(SESSION_KEY, new State(source.trim(), analysis));
            return "redirect:/inbox/result";
        } catch (DocumentReadException | AiException e) {
            addPasteModel(model);
            model.addAttribute("text", text);
            model.addAttribute("inboxError", msg(e));
            return "inbox/index";
        }
    }

    @GetMapping("/result")
    public String result(@AuthenticationPrincipal UserDetails userDetails, HttpSession session, Model model) {
        State state = state(session);
        if (state == null) {
            return "redirect:/inbox";
        }
        addResultModel(model, state, userService.findByEmail(userDetails.getUsername()));
        model.addAttribute("mailSaveForm", MailSaveForm.from(state.analysis(), LocalDate.now(clock)));
        return "inbox/result";
    }

    @PostMapping("/save")
    public String save(@AuthenticationPrincipal UserDetails userDetails,
                       @Valid @ModelAttribute MailSaveForm mailSaveForm, BindingResult bindingResult,
                       HttpSession session, Model model, RedirectAttributes redirectAttributes) {
        State state = state(session);
        if (state == null) {
            return "redirect:/inbox";
        }
        if (bindingResult.hasErrors()) {
            addResultModel(model, state, userService.findByEmail(userDetails.getUsername()));
            return "inbox/result";
        }
        User user = userService.findByEmail(userDetails.getUsername());
        MailSaveService.SaveResult r = mailSaveService.save(user, mailSaveForm);
        session.setAttribute(SESSION_KEY, new State(state.text(), state.analysis(), r.applicationId(), state.appliedSessions(), state.place()));
        String status = r.newStatus() == null ? "" : messageSource.getMessage("inbox.saved.status",
                new Object[]{messageSource.getMessage("status." + r.newStatus().name(), null,
                        r.newStatus().getLabel(), LocaleContextHolder.getLocale())}, LocaleContextHolder.getLocale());
        redirectAttributes.addFlashAttribute("message", messageSource.getMessage("inbox.saved",
                new Object[]{r.interviews(), r.tasks()}, LocaleContextHolder.getLocale()) + status);
        return "redirect:/inbox/result";
    }

    /** 説明会の一覧から、選んだものを登録する（予定に入れて、申込メールを出す） */
    @PostMapping("/sessions")
    public String saveSessions(@AuthenticationPrincipal UserDetails userDetails,
                               @Valid @ModelAttribute SessionSaveForm sessionSaveForm, BindingResult bindingResult,
                               HttpSession session, Model model, RedirectAttributes redirectAttributes) {
        State state = state(session);
        if (state == null || state.analysis().sessions().isEmpty()) {
            return "redirect:/inbox";
        }
        User user = userService.findByEmail(userDetails.getUsername());
        if (bindingResult.hasErrors()) {
            addResultModel(model, state, user);
            return "inbox/result";
        }
        List<Integer> picked = sessionSaveForm.getPicks().stream()
                .filter(SessionSaveForm.Pick::isSelected).map(SessionSaveForm.Pick::getIndex).toList();
        if (picked.isEmpty()) {
            redirectAttributes.addFlashAttribute("message", messageSource.getMessage("inbox.sessions.none", null,
                    LocaleContextHolder.getLocale()));
            return "redirect:/inbox/result";
        }
        MailSaveService.SessionSaveResult r = mailSaveService.saveSessions(user, state.analysis(), picked, LocalDateTime.now(clock));
        session.setAttribute(SESSION_KEY, new State(state.text(), state.analysis(), state.savedApplicationId(),
                r.indexes(), sessionSaveForm.getPlace()));
        redirectAttributes.addFlashAttribute("message", messageSource.getMessage("inbox.sessions.saved",
                new Object[]{r.sessions(), r.deadlines()}, LocaleContextHolder.getLocale()));
        return "redirect:/inbox/result#apply";
    }

    @PostMapping("/reply")
    public String reply(@AuthenticationPrincipal UserDetails userDetails,
                        @RequestParam(required = false) ReplyIntent intent,
                        @RequestParam(required = false) String note,
                        HttpSession session, Model model) {
        State state = state(session);
        if (state == null) {
            return "redirect:/inbox";
        }
        addResultModel(model, state, userService.findByEmail(userDetails.getUsername()));
        model.addAttribute("mailSaveForm", MailSaveForm.from(state.analysis(), LocalDate.now(clock)));
        if (state.analysis().noReply()) {
            return "inbox/result";   // 送信専用のメールには返信を作らない（AI も使わない）
        }
        ReplyIntent chosen = intent == null ? defaultIntent(state.analysis()) : intent;
        model.addAttribute("intent", chosen);
        model.addAttribute("note", note);
        User user = userService.findByEmail(userDetails.getUsername());
        try {
            ReplyDraft draft = replyService.draft(user, state.text(), chosen, note);
            model.addAttribute("draft", draft);
        } catch (AiException e) {
            model.addAttribute("replyError", msg(e));
        }
        return "inbox/result";
    }

    @PostMapping("/clear")
    public String clear(HttpSession session) {
        session.removeAttribute(SESSION_KEY);
        return "redirect:/inbox";
    }

    private static State state(HttpSession session) {
        return session.getAttribute(SESSION_KEY) instanceof State s ? s : null;
    }

    private void addPasteModel(Model model) {
        model.addAttribute("samples", InboxSamples.all(LocalDate.now()));
        model.addAttribute("maxLength", InputLimits.JD_TEXT);
    }

    private void addResultModel(Model model, State state, User user) {
        model.addAttribute("analysis", state.analysis());
        model.addAttribute("text", state.text());
        model.addAttribute("savedApplicationId", state.savedApplicationId());
        model.addAttribute("intents", ReplyIntent.values());
        model.addAttribute("statuses", ApplicationStatus.values());
        model.addAttribute("noteMax", ReplyService.NOTE_MAX);
        if (!model.containsAttribute("intent")) {
            model.addAttribute("intent", defaultIntent(state.analysis()));
        }
        if (!state.analysis().sessions().isEmpty()) {
            // 説明会の一覧：申し込めるかの判定（コードで）と、申込メール（登録したあと）
            StudentProfileService.Profile me = studentProfileService.get(user);
            LocalDateTime now = LocalDateTime.now(clock);
            List<SessionCheck.Result> checks = state.analysis().sessions().stream()
                    .map(x -> SessionCheck.check(x, state.analysis().apply(), me, now)).toList();
            model.addAttribute("checks", checks);
            // すべて「終了」か「締切が過ぎた」なら、上にお知らせを出す（要約は「申し込んでください」と書くことがあるため）
            model.addAttribute("allSessionsOver", !checks.isEmpty() && checks.stream()
                    .allMatch(c -> c.verdict() == SessionCheck.Verdict.PAST || c.verdict() == SessionCheck.Verdict.CLOSED));
            model.addAttribute("profileSet", me.jlpt() != null || me.courseYears() != null);
            model.addAttribute("profileAvailable", studentProfileService.available());
            if (!model.containsAttribute("sessionSaveForm")) {
                SessionSaveForm form = new SessionSaveForm();
                for (int i = 0; i < checks.size(); i++) {
                    SessionSaveForm.Pick pick = new SessionSaveForm.Pick();
                    pick.setIndex(i);
                    pick.setSelected(state.appliedSessions().isEmpty() ? checks.get(i).preselect() : state.appliedSessions().contains(i));
                    form.getPicks().add(pick);
                }
                form.setPlace(state.place());
                model.addAttribute("sessionSaveForm", form);
            }
            if (!state.appliedSessions().isEmpty()) {
                model.addAttribute("applyMail", ApplyMail.build(state.analysis(), state.appliedSessions(), state.place(), user.getName(), me));
            }
        }
    }

    /** メールの種類から、よく使う返信を選んでおく */
    static ReplyIntent defaultIntent(MailAnalysis a) {
        return switch (a.kind()) {
            case REJECTED, OFFER -> ReplyIntent.THANKS;
            default -> ReplyIntent.ATTEND;
        };
    }

    private String msg(LocalizedError e) {
        return messageSource.getMessage(e.getCode(), e.getArgs(), LocaleContextHolder.getLocale());
    }
}
