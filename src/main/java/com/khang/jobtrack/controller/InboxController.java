package com.khang.jobtrack.controller;

import com.khang.jobtrack.ai.AiException;
import com.khang.jobtrack.common.LocalizedError;
import com.khang.jobtrack.dto.MailSaveForm;
import com.khang.jobtrack.entity.ApplicationStatus;
import com.khang.jobtrack.entity.User;
import com.khang.jobtrack.importer.DocumentReadException;
import com.khang.jobtrack.importer.SourceTextReader;
import com.khang.jobtrack.inbox.InboxSamples;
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
import java.time.LocalDate;

/**
 * メールを貼るだけ（受信箱）
 *   GET  /inbox          メールを貼る・ファイルを選ぶ・例のメールで試す
 *   POST /inbox          AI で読む → 結果画面へ（もう一度押しても AI を使わないように、結果はセッションに置いてリダイレクト）
 *   GET  /inbox/result   読んだ結果（要約・すること・むずかしい言葉）＋ 登録フォーム ＋ 返信を作る
 *   POST /inbox/save     確認した内容を登録（企業・応募・面接・タスク・状況）
 *   POST /inbox/reply    返信メールの下書きを作る
 *   POST /inbox/clear    結果を消して、次のメールへ
 */
@Controller
@RequestMapping("/inbox")
public class InboxController {

    static final String SESSION_KEY = "jt.inbox";

    /** セッションに置く（セッションは DB に保存されるので Serializable） */
    record State(String text, MailAnalysis analysis, Long savedApplicationId) implements Serializable {
    }

    private final UserService userService;
    private final SourceTextReader sourceTextReader;
    private final MailAnalysisService mailAnalysisService;
    private final MailSaveService mailSaveService;
    private final ReplyService replyService;
    private final MessageSource messageSource;

    public InboxController(UserService userService, SourceTextReader sourceTextReader,
                           MailAnalysisService mailAnalysisService, MailSaveService mailSaveService,
                           ReplyService replyService, MessageSource messageSource) {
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
            session.setAttribute(SESSION_KEY, new State(source.trim(), analysis, null));
            return "redirect:/inbox/result";
        } catch (DocumentReadException | AiException e) {
            addPasteModel(model);
            model.addAttribute("text", text);
            model.addAttribute("inboxError", msg(e));
            return "inbox/index";
        }
    }

    @GetMapping("/result")
    public String result(HttpSession session, Model model) {
        State state = state(session);
        if (state == null) {
            return "redirect:/inbox";
        }
        addResultModel(model, state);
        model.addAttribute("mailSaveForm", MailSaveForm.from(state.analysis()));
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
            addResultModel(model, state);
            return "inbox/result";
        }
        User user = userService.findByEmail(userDetails.getUsername());
        MailSaveService.SaveResult r = mailSaveService.save(user, mailSaveForm);
        session.setAttribute(SESSION_KEY, new State(state.text(), state.analysis(), r.applicationId()));
        String status = r.newStatus() == null ? "" : messageSource.getMessage("inbox.saved.status",
                new Object[]{messageSource.getMessage("status." + r.newStatus().name(), null,
                        r.newStatus().getLabel(), LocaleContextHolder.getLocale())}, LocaleContextHolder.getLocale());
        redirectAttributes.addFlashAttribute("message", messageSource.getMessage("inbox.saved",
                new Object[]{r.interviews(), r.tasks()}, LocaleContextHolder.getLocale()) + status);
        return "redirect:/inbox/result";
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
        addResultModel(model, state);
        model.addAttribute("mailSaveForm", MailSaveForm.from(state.analysis()));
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

    private void addResultModel(Model model, State state) {
        model.addAttribute("analysis", state.analysis());
        model.addAttribute("text", state.text());
        model.addAttribute("savedApplicationId", state.savedApplicationId());
        model.addAttribute("intents", ReplyIntent.values());
        model.addAttribute("statuses", ApplicationStatus.values());
        model.addAttribute("noteMax", ReplyService.NOTE_MAX);
        if (!model.containsAttribute("intent")) {
            model.addAttribute("intent", defaultIntent(state.analysis()));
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
