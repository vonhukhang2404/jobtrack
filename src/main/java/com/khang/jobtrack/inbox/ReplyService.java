package com.khang.jobtrack.inbox;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.khang.jobtrack.ai.AiClient;
import com.khang.jobtrack.ai.AiException;
import com.khang.jobtrack.ai.AiMemo;
import com.khang.jobtrack.entity.User;
import com.khang.jobtrack.service.AiUsageService;
import com.khang.jobtrack.validation.InputLimits;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.List;

/**
 * 企業への返信メールを AI で作る ／ 自分で書いた日本語の敬語を AI で直す。
 * 説明は利用者の言語（ベトナム語・英語、日本語ならやさしい日本語）で出す。
 * 送信はしない（下書きをコピーして、自分のメールで送る）。
 */
@Service
public class ReplyService {

    public static final int NOTE_MAX = 500;
    public static final int MAX_POINTS = 5;
    public static final int MAX_CHANGES = 8;

    private final AiClient aiClient;
    private final AiUsageService aiUsageService;
    private final AiMemo aiMemo;
    // AI が配列の代わりに1つだけ返しても読めるように
    private final JsonMapper jsonMapper = JsonMapper.builder()
            .enable(DeserializationFeature.ACCEPT_SINGLE_VALUE_AS_ARRAY).build();

    public ReplyService(AiClient aiClient, AiUsageService aiUsageService, AiMemo aiMemo) {
        this.aiClient = aiClient;
        this.aiUsageService = aiUsageService;
        this.aiMemo = aiMemo;
    }

    /**
     * @param mail   企業から届いたメール
     * @param intent 伝えたいこと
     * @param note   自分の言葉で書いた補足（希望日・理由など。どの言語でもよい）
     */
    public ReplyDraft draft(User user, String mail, ReplyIntent intent, String note) {
        if (mail == null || mail.isBlank()) {
            throw new AiException("inbox.error.empty");
        }
        if (mail.length() > InputLimits.JD_TEXT) {
            throw new AiException("inbox.error.tooLong", InputLimits.JD_TEXT);
        }
        String cleanNote = note == null ? "" : note.trim();
        if (cleanNote.length() > NOTE_MAX) {
            throw new AiException("inbox.error.noteTooLong", NOTE_MAX);
        }
        String prompt = buildDraftPrompt(user, mail.trim(), intent, cleanNote);
        return aiMemo.get(prompt, () -> call(user, prompt), this::parseDraft);
    }

    public KeigoCheck check(User user, String text) {
        if (text == null || text.isBlank()) {
            throw new AiException("keigo.error.empty");
        }
        if (text.length() > InputLimits.MEMO) {
            throw new AiException("keigo.error.tooLong", InputLimits.MEMO);
        }
        String prompt = buildCheckPrompt(user, text.trim());
        return aiMemo.get(prompt, () -> call(user, prompt), this::parseCheck);
    }

    /** 覚えていないときだけ、回数を使って AI を呼ぶ */
    private String call(User user, String prompt) {
        aiUsageService.consume(user);
        return aiClient.generateJson(prompt);
    }

    /** 説明を書く言語 */
    static String explainLanguage() {
        String lang = MailAnalysisService.nativeLanguage();
        return lang == null ? "やさしい日本語" : lang;
    }

    /**
     * プロンプトの考え方：
     * - 就活の返信メールの決まった形（件名に「Re:」と用件、宛名、名乗り、本文、結び、署名）で書かせる
     * - 名前は登録した名前を使う。学校名などわからないことは【 】で空けて、自分で入れてもらう
     * - 日時など、メールと補足に書いていないことを作らせない
     */
    public String buildDraftPrompt(User user, String mail, ReplyIntent intent, String note) {
        return """
                あなたは、日本で就職活動をしている外国人留学生を助けるアシスタントです。
                次の「企業からのメール」に返信するメールを、ビジネスメールの正しい敬語で書いてください。

                伝えたいこと：%s
                本人の補足（どの言語でも、内容を日本語の敬語にしてください）：%s
                本人の名前：%s

                ルール：
                - 件名は「Re: 元の件名」の形。元の件名が分からなければ、用件が分かる短い件名。
                - 本文は「宛名（会社名・部署・担当者名 様）→ 名乗り → お礼 → 用件 → 結び → 署名」の順。
                - 学校名・電話番号など分からないことは【学校名】のように【 】で空けてください。
                - メールと補足に書いていない日時や事実を作らないでください。
                - 長すぎず、丁寧で自然な日本語にしてください。
                - points: 本文で使った大切な敬語の表現を最大5つ。phrase（表現）と meaning（%sでの意味と使い方を1文で）。

                回答は次の形の JSON だけを返してください。
                {"subject":"","body":"","points":[{"phrase":"","meaning":""}]}

                企業からのメール：
                ""\"
                %s
                ""\"
                """.formatted(intent.getInstruction(), note.isEmpty() ? "（なし）" : note,
                user.getName(), explainLanguage(), mail);
    }

    public String buildCheckPrompt(User user, String text) {
        return """
                あなたは、日本で就職活動をしている外国人留学生の日本語の先生です。
                次の文章（企業へのメール・ES・面接で話す内容など）を、ビジネスで使える正しい敬語・自然な日本語に直してください。

                ルール：
                - 意味は変えないでください。内容を足さないでください。
                - 企業に送る文として直してください。よくある間違いにも注意してください：
                  「了解しました」→「承知いたしました」、二重敬語（「拝見させていただく」など）、
                  書き言葉は「貴社」・話し言葉は「御社」、「よろしくです」などのくだけた言い方。
                - 直す必要がなければ、corrected は元の文章のままにして、changes は空にしてください。
                - changes: 直したところを最大8つ。before（元の言い方）、after（直した言い方）、why（%sで、なぜ直したかを1文で）。
                - comment: 全体へのひとこと（%sで1〜2文）。

                回答は次の形の JSON だけを返してください。
                {"corrected":"","comment":"","changes":[{"before":"","after":"","why":""}]}

                文章：
                ""\"
                %s
                ""\"
                """.formatted(explainLanguage(), explainLanguage(), text);
    }

    public ReplyDraft parseDraft(String json) {
        DraftJson r = read(json, DraftJson.class);
        String body = trim(r.body());
        if (body.isEmpty()) {
            throw new AiException("ai.error.parse");
        }
        List<ReplyDraft.Point> points = new ArrayList<>();
        if (r.points() != null) {
            for (PointJson p : r.points()) {
                if (p != null && p.phrase() != null && !p.phrase().isBlank() && points.size() < MAX_POINTS) {
                    points.add(new ReplyDraft.Point(cut(p.phrase().trim(), 100), cut(trim(p.meaning()), 300)));
                }
            }
        }
        return new ReplyDraft(cut(trim(r.subject()), 200), cut(body, 5000), points);
    }

    public KeigoCheck parseCheck(String json) {
        CheckJson r = read(json, CheckJson.class);
        String corrected = trim(r.corrected());
        if (corrected.isEmpty()) {
            throw new AiException("ai.error.parse");
        }
        List<KeigoCheck.Change> changes = new ArrayList<>();
        if (r.changes() != null) {
            for (ChangeJson c : r.changes()) {
                if (c != null && c.after() != null && !c.after().isBlank() && changes.size() < MAX_CHANGES) {
                    changes.add(new KeigoCheck.Change(cut(trim(c.before()), 200), cut(c.after().trim(), 200),
                            cut(trim(c.why()), 300)));
                }
            }
        }
        return new KeigoCheck(cut(corrected, 5000), cut(trim(r.comment()), 500), changes);
    }

    private <T> T read(String json, Class<T> type) {
        try {
            T r = jsonMapper.readValue(json, type);
            if (r == null) {
                throw new AiException("ai.error.parse");
            }
            return r;
        } catch (JacksonException e) {
            throw new AiException("ai.error.parse", e);
        }
    }

    private static String trim(String s) {
        return s == null ? "" : s.trim();
    }

    private static String cut(String s, int max) {
        return s.length() > max ? s.substring(0, max) : s;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record DraftJson(String subject, String body, List<PointJson> points) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record PointJson(String phrase, String meaning) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record CheckJson(String corrected, String comment, List<ChangeJson> changes) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ChangeJson(String before, String after, String why) {
    }
}
