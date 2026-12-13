package com.khang.jobtrack.inbox;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.khang.jobtrack.ai.AiClient;
import com.khang.jobtrack.ai.AiException;
import com.khang.jobtrack.ai.AiMemo;
import com.khang.jobtrack.entity.ApplicationStatus;
import com.khang.jobtrack.entity.User;
import com.khang.jobtrack.service.AiUsageService;
import com.khang.jobtrack.validation.InputLimits;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 企業から届いたメール・案内を AI で読む（「メールを貼るだけ」の中心）。
 *  1. 種類（説明会・面接・結果…）を判定
 *  2. やさしい日本語＋母語で要約し、することとむずかしい言葉を出す
 *  3. 日時のある予定・締切を取り出す（登録は MailSaveService、人が確認してから）
 */
@Service
public class MailAnalysisService {

    public static final int MAX_TODO = 4;
    public static final int MAX_EVENTS = 5;
    public static final int MAX_WORDS = 5;
    public static final int MAX_SESSIONS = 20;

    private final AiClient aiClient;
    private final AiUsageService aiUsageService;
    private final AiMemo aiMemo;
    // AI が配列の代わりに1つだけ返しても読めるように
    private final JsonMapper jsonMapper = JsonMapper.builder()
            .enable(DeserializationFeature.ACCEPT_SINGLE_VALUE_AS_ARRAY).build();

    public MailAnalysisService(AiClient aiClient, AiUsageService aiUsageService, AiMemo aiMemo) {
        this.aiClient = aiClient;
        this.aiUsageService = aiUsageService;
        this.aiMemo = aiMemo;
    }

    public MailAnalysis analyze(User user, String text, LocalDate today) {
        if (text == null || text.isBlank()) {
            throw new AiException("inbox.error.empty");
        }
        if (text.length() > InputLimits.JD_TEXT) {
            throw new AiException("inbox.error.tooLong", InputLimits.JD_TEXT);
        }
        String prompt = buildPrompt(text.trim(), today, nativeLanguage());
        return aiMemo.get(prompt, () -> {
            aiUsageService.consume(user);   // 1 日の上限（超えたら AiException）。覚えていた結果なら使わない
            return aiClient.generateJson(prompt);
        }, json -> parse(json, today, text));
    }

    /**
     * 母語の要約をどの言語で作るか。今の画面の言語に合わせる（展示会で言語を切り替えて見せられるように）。
     * 日本語の画面なら作らない（null）
     */
    static String nativeLanguage() {
        return switch (LocaleContextHolder.getLocale().getLanguage()) {
            case "vi" -> "ベトナム語";
            case "en" -> "英語";
            default -> null;
        };
    }

    /**
     * プロンプトの考え方：
     * - 読む人は「日本で就活中の留学生」。要約はやさしい日本語（短い文・むずかしい言葉に説明）
     * - 種類・状況・予定の種類は決まった英単語で答えさせ、プログラムで扱えるようにする
     * - 年が書いていない日付は「今日以降で一番近い日」にする（12月に「1月10日」と来たら来年）
     * - 候補日がいくつもあって選ぶメールは、予定として登録しない（まだ決まっていないため）。候補日は「すること」に書かせる
     * - 締切は必ず予定（DEADLINE）にさせる。AI が忘れても、返信の締切はプログラムで足す（addReplyDeadline）
     * - 書いていないことを作らせない
     */
    public String buildPrompt(String text, LocalDate today, String nativeLang) {
        String nativeRule = nativeLang == null
                ? "- summaryNative は空文字にしてください。\n"
                : "- summaryNative: " + nativeLang + "で2〜3文の要約。日本の就職活動の用語は、日本語を（）で書き添えてください。\n";
        String meaningLang = nativeLang == null ? "やさしい日本語" : nativeLang;
        return """
                あなたは、日本で就職活動をしている外国人留学生を助けるアシスタントです。
                次の文章は、企業や学校から届いたメールや案内です。内容を読み取って、JSON で返してください。

                ルール：
                - kind は次の1つ：INFO_SESSION（説明会・セミナーの案内）、INTERVIEW（面接の案内・日程）、PASSED（選考の通過・次の選考の案内）、REJECTED（不合格・お見送り）、OFFER（内定）、SUBMISSION（ES・書類・課題の提出のお願い）、NOTICE（就活サイトや学校からの通知。「新着メッセージがあります」など、選考の連絡ではないもの）、SESSION_LIST（学校などからの、いくつもの企業の説明会の一覧）、OTHER
                - company は、採用をしている企業の名前だけ。就活サイト・学校・送信サービスの名前は入れず、空文字にしてください。position は職種。書いていなければ空文字。
                - summaryEasy: やさしい日本語で2〜3文の要約。短い文にして、むずかしい言葉には（）でかんたんな説明をつけてください。締切があれば、その日も書いてください。
                %s- todo: 受け取った人がすること（返信・準備・持ち物・提出など）を、やさしい日本語で短く、最大4つ。
                - events: 文章に書いてある日時の予定と締切。
                  type は INTERVIEW（面接）、EVENT（説明会・イベント）、DEADLINE（提出や返信の締切）のどれか。
                  title は短い名前（例：一次面接、会社説明会、エントリーシートの提出、参加の返信）。
                  date は yyyy-MM-dd。年が書いていなければ、今日（%s）以降で一番近い日にしてください。
                  time は HH:mm（書いていなければ空文字）。round は何次面接か（分からなければ 1）。
                  format は ONLINE（オンライン・電話）か OFFLINE（対面）（分からなければ空文字）。
                  応募締切・提出期限・返信期限などの締切は、必ず DEADLINE として events に入れてください（title の例：応募の締切）。
                  候補日がいくつかあって、その中から選ぶ場合は、events に入れず、todo に「候補日（12/21 13:00、1/7 13:00）から選んで申し込む」のように、候補日の日時も書いてください。
                - status: この連絡で分かる選考の状況。ENTRY、DOCUMENT、FIRST_INTERVIEW、SECOND_INTERVIEW、FINAL_INTERVIEW、OFFER、REJECTED のどれか。分からなければ空文字。
                - reply: 企業に返信が必要なら true。replyBy は返信の締切（yyyy-MM-dd、なければ空文字）。
                - noReply: 「送信専用」「返信できません」など、このメールに返信してはいけないと書いてあれば true。そのときは reply を false にしてください。
                - todo には、サイトにログインして確認する、など本当にすることを書いてください。
                - kind が SESSION_LIST のとき：
                  company と position は空文字、events は空にして、sessions に説明会を1つずつ、書いてある順に全部入れてください（最大20）。
                  sessions の各項目：company（企業名。「様」はつけない）、month と day（数字）、time（開始時刻 HH:mm）、
                  format（ONLINE か OFFLINE）、positions（募集職種を短く）、
                  jlpt（留学生に必要な日本語能力試験のレベルの数字。N1以上なら1、N2以上なら2。書いていなければ null）、
                  minCourseYears（「4年制コースのみ」なら4。なければ null）、
                  requirement（そのほかの応募条件を短く。例：AWSの学習経験が必要。なければ空文字）。
                  apply：email（申し込み先のメールアドレス）、daysBefore（締切が開催日の何日前か。「1週間前」なら7。なければ null）、
                  time（締切の時刻 HH:mm。なければ空文字）、howTo（申し込み方を、やさしい日本語で1〜2文）。
                  年は書かず、月と日だけを数字で入れてください（年はプログラムが決めます）。
                - words: 留学生にはむずかしい言葉を最大5つ。word（言葉）、reading（ひらがな）、meaning（%sでの意味）。
                - 文章に書いていないことを作らないでください。

                回答は次の形の JSON だけを返してください。
                {"kind":"","company":"","position":"","summaryEasy":"","summaryNative":"","todo":[""],
                 "events":[{"type":"","title":"","date":"","time":"","round":1,"format":""}],
                 "status":"","reply":false,"replyBy":"","noReply":false,"words":[{"word":"","reading":"","meaning":""}],
                 "sessions":[{"company":"","month":1,"day":1,"time":"","format":"","positions":"","jlpt":null,"minCourseYears":null,"requirement":""}],
                 "apply":{"email":"","daysBefore":null,"time":"","howTo":""}}

                文章：
                ""\"
                %s
                ""\"
                """.formatted(nativeRule, today, meaningLang, text);
    }

    /**
     * AI の回答を読む。読めない JSON は AiException。
     * おかしな値は捨てる：日付が読めない・2000〜2100 年の外の予定、知らない種類、長すぎる文字列は切る。
     */
    public MailAnalysis parse(String json, LocalDate today) {
        return parse(json, today, null);
    }

    /**
     * text（元のメール）があれば、メールに年が書いていない日付の年をプログラムで決め直す（fixYear）。
     */
    public MailAnalysis parse(String json, LocalDate today, String text) {
        ResultJson r;
        try {
            r = jsonMapper.readValue(json, ResultJson.class);
        } catch (JacksonException e) {
            throw new AiException("ai.error.parse", e);
        }
        if (r == null) {
            throw new AiException("ai.error.parse");
        }
        List<String> todo = new ArrayList<>();
        if (r.todo() != null) {
            r.todo().stream().filter(t -> t != null && !t.isBlank()).map(t -> cut(t.trim(), 200))
                    .limit(MAX_TODO).forEach(todo::add);
        }
        List<MailAnalysis.Event> events = new ArrayList<>();
        if (r.events() != null) {
            for (EventJson e : r.events()) {
                MailAnalysis.Event event = toEvent(e);
                if (event != null && events.size() < MAX_EVENTS) {
                    events.add(event);
                }
            }
        }
        List<MailAnalysis.Word> words = new ArrayList<>();
        if (r.words() != null) {
            for (WordJson w : r.words()) {
                if (w != null && w.word() != null && !w.word().isBlank() && words.size() < MAX_WORDS) {
                    String word = cut(w.word().trim(), 50);
                    // カタカナ・英数字だけの言葉（マイページ など）に、ひらがなのふりがなは要らない
                    String reading = KANA_OR_ASCII.matcher(word).matches() ? "" : cut(trim(w.reading()), 50);
                    words.add(new MailAnalysis.Word(word, reading, cut(trim(w.meaning()), 200)));
                }
            }
        }
        List<MailAnalysis.Session> sessions = new ArrayList<>();
        if (r.sessions() != null) {
            for (SessionJson x : r.sessions()) {
                MailAnalysis.Session session = toSession(x, today);
                if (session != null && sessions.size() < MAX_SESSIONS) {
                    sessions.add(session);
                }
            }
        }
        boolean replyNeeded = isTrue(r.reply()) && !isTrue(r.noReply());
        String mail = text == null ? null : java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFKC);
        MailAnalysis.ApplyRule apply = fillApplyFromMail(toApply(r.apply()), sessions, mail);
        sessions.replaceAll(x -> fillSessionTime(x, text));   // 元の文で探す（NFKC だと「⑨」が「9」になり日付とくっつく）
        events.replaceAll(e -> new MailAnalysis.Event(e.type(), e.title(), fixYear(e.date(), mail, today), e.time(), e.round(), e.format()));
        LocalDate replyBy = fixYear(parseDate(r.replyBy()), mail, today);
        addReplyDeadline(events, replyNeeded, replyBy);
        return new MailAnalysis(MailKind.parse(r.kind()), cut(trim(r.company()), 100), cut(trim(r.position()), 100),
                cut(trim(r.summaryEasy()), 1000), cut(trim(r.summaryNative()), 1000), todo, events,
                parseStatus(r.status()), replyNeeded, replyBy,
                isTrue(r.noReply()), words, sessions, apply);
    }

    /**
     * 返信が必要で締切の日が分かっているのに、AI が締切を予定に入れなかったときは、プログラムで足す。
     * （実際の企業メールで、AI が「返信の締切」を予定に入れないことがあった。docs/difficulties.md #81）
     * 同じ日の締切がもうあれば足さない。
     */
    static void addReplyDeadline(List<MailAnalysis.Event> events, boolean replyNeeded, LocalDate replyBy) {
        if (!replyNeeded || replyBy == null || events.size() >= MAX_EVENTS) {
            return;
        }
        boolean exists = events.stream().anyMatch(e -> e.type() == MailAnalysis.EventType.DEADLINE && replyBy.equals(e.date()));
        if (!exists) {
            events.add(new MailAnalysis.Event(MailAnalysis.EventType.DEADLINE, "返信の締切", replyBy, null, 1, ""));
        }
    }

    private static final java.util.regex.Pattern KANA_OR_ASCII =
            java.util.regex.Pattern.compile("[\\p{IsKatakana}ー・\\p{ASCII}０-９Ａ-Ｚａ-ｚ]+");

    private static MailAnalysis.Event toEvent(EventJson e) {
        if (e == null) {
            return null;
        }
        LocalDate date = parseDate(e.date());
        if (date == null) {
            return null;   // 日付のない予定は登録できない
        }
        MailAnalysis.EventType type;
        try {
            type = MailAnalysis.EventType.valueOf(trim(e.type()).toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            type = MailAnalysis.EventType.DEADLINE;
        }
        String title = cut(trim(e.title()), 100);
        if (title.isEmpty()) {
            title = switch (type) {
                case INTERVIEW -> "面接";
                case EVENT -> "説明会";
                case DEADLINE -> "締切";
            };
        }
        int round = toInt(e.round());
        if (round < 1 || round > InputLimits.ROUND_MAX) {
            round = 1;
        }
        String format = trim(e.format()).toUpperCase(Locale.ROOT);
        if (!List.of("ONLINE", "OFFLINE").contains(format)) {
            format = "";
        }
        return new MailAnalysis.Event(type, title, date, parseTime(e.time()), round, format);
    }

    private static MailAnalysis.Session toSession(SessionJson x, LocalDate today) {
        if (x == null || x.company() == null || x.company().isBlank()) {
            return null;
        }
        LocalDate date = inferDate(toInt(x.month()), toInt(x.day()), today);
        if (date == null) {
            return null;   // 日付のない説明会は登録できない
        }
        String format = trim(x.format()).toUpperCase(Locale.ROOT);
        Integer jlpt = toInt(x.jlpt()) >= 1 && toInt(x.jlpt()) <= 5 ? toInt(x.jlpt()) : null;
        Integer course = toInt(x.minCourseYears()) >= 1 && toInt(x.minCourseYears()) <= 6 ? toInt(x.minCourseYears()) : null;
        String company = trim(x.company()).replaceAll("\\s*様$", "");
        return new MailAnalysis.Session(cut(company, 100), date, parseTime(x.time()),
                List.of("ONLINE", "OFFLINE").contains(format) ? format : "", cut(trim(x.positions()), 200),
                jlpt, course, cut(trim(x.requirement()), 200));
    }

    private static MailAnalysis.ApplyRule toApply(ApplyJson a) {
        if (a == null) {
            return null;
        }
        String email = trim(a.email());
        if (!email.matches("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}") || email.length() > 100) {
            email = "";   // メールアドレスに見えないものは使わない（mailto に入れるため）
        }
        int days = toInt(a.daysBefore());
        return new MailAnalysis.ApplyRule(email, days >= 1 && days <= 60 ? days : null, parseTime(a.time()),
                cut(trim(a.howTo()), 300));
    }

    private static final java.util.regex.Pattern DAYS_BEFORE =
            java.util.regex.Pattern.compile("(\\d{1,2})\\s*(日|週間)前(?:の)?\\s*(?:(\\d{1,2}):(\\d{2}))?");
    private static final java.util.regex.Pattern EMAIL =
            java.util.regex.Pattern.compile("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}");

    /**
     * 説明会の一覧で、AI が「申込締切（開催日の何日前か）」や申込先のメールを読み落としたときは、メールの文から補う。
     * 本番の AI は、同じ学校のお知らせでも「開催日の1週間前15:30まで」を返したり返さなかったりした（docs/difficulties.md #82）。
     * AI が読めた値はそのまま使い、足りないところだけを埋める。
     */
    static MailAnalysis.ApplyRule fillApplyFromMail(MailAnalysis.ApplyRule apply, List<MailAnalysis.Session> sessions, String mail) {
        if (mail == null || sessions.isEmpty()) {
            return apply;
        }
        Integer days = apply == null ? null : apply.daysBefore();
        LocalTime time = apply == null ? null : apply.time();
        String email = apply == null ? "" : apply.email();
        if (days == null) {
            java.util.regex.Matcher m = DAYS_BEFORE.matcher(mail);
            if (m.find()) {
                int n = Integer.parseInt(m.group(1)) * ("週間".equals(m.group(2)) ? 7 : 1);
                days = n >= 1 && n <= 60 ? n : null;
                if (time == null && m.group(3) != null) {
                    time = parseTime(m.group(3) + ":" + m.group(4));
                }
            }
        }
        if (email.isEmpty()) {
            java.util.regex.Matcher m = EMAIL.matcher(mail);
            if (m.find() && m.group().length() <= 100) {
                email = m.group();
            }
        }
        if (apply == null && days == null && email.isEmpty()) {
            return null;
        }
        return new MailAnalysis.ApplyRule(email, days, time, apply == null ? "" : apply.howTo());
    }

    /** 説明会の時刻を AI が読み落としたら、同じ日付と会社名が書いてある行から「15:30」のような時刻を探す */
    static MailAnalysis.Session fillSessionTime(MailAnalysis.Session s, String mail) {
        if (mail == null || s.time() != null || s.date() == null || s.company().length() < 2) {
            return s;
        }
        String head = s.company().substring(0, Math.min(4, s.company().length()));
        java.util.regex.Pattern date = java.util.regex.Pattern.compile(
                "(?<![0-9０-９])0?" + s.date().getMonthValue() + "/0?" + s.date().getDayOfMonth() + "(?![0-9])[^\\n]*?(\\d{1,2})[:：](\\d{2})");
        for (String line : mail.split("\\R")) {
            if (!line.contains(head)) {
                continue;
            }
            java.util.regex.Matcher m = date.matcher(line);
            if (m.find()) {
                LocalTime t = parseTime(m.group(1) + ":" + m.group(2));
                if (t != null) {
                    return new MailAnalysis.Session(s.company(), s.date(), t, s.format(), s.positions(),
                            s.jlpt(), s.minCourseYears(), s.requirement());
                }
            }
        }
        return s;
    }

    /**
     * メールに年が書いていないのに AI が年を付けた日付は、年をプログラムで決め直す（説明会の一覧と同じ inferDate）。
     * 本番の AI は、同じ「11/12」でも今年（過去）と来年を、その時によって返した（docs/difficulties.md #81）。
     * メールにその年（例：2027）が書いてあれば、AI の日付をそのまま使う。
     */
    static LocalDate fixYear(LocalDate date, String mail, LocalDate today) {
        if (date == null || mail == null || mail.contains(String.valueOf(date.getYear()))) {
            return date;
        }
        LocalDate inferred = inferDate(date.getMonthValue(), date.getDayOfMonth(), today);
        return inferred != null ? inferred : date;
    }

    /**
     * 月・日から日付を決める。年は「今日の 60 日前〜305 日後」に入るものにする。
     * 例：今日が 12/11 なら、12/7 は今年（もう終わった説明会）、1/15 は来年。
     * ありえない日付（2/30 など）は null。
     */
    static LocalDate inferDate(int month, int day, LocalDate today) {
        for (int y = today.getYear() - 1; y <= today.getYear() + 1; y++) {
            try {
                LocalDate d = LocalDate.of(y, month, day);
                if (!d.isBefore(today.minusDays(60)) && !d.isAfter(today.plusDays(305))) {
                    return d;
                }
            } catch (java.time.DateTimeException e) {
                return null;
            }
        }
        return null;
    }

    static LocalDate parseDate(String s) {
        try {
            LocalDate d = s == null || s.isBlank() ? null : LocalDate.parse(s.trim());
            return d != null && InputLimits.inRange(d) ? d : null;
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    static LocalTime parseTime(String s) {
        if (s == null || !s.trim().matches("\\d{1,2}:\\d{2}")) {
            return null;
        }
        String[] hm = s.trim().split(":");
        int h = Integer.parseInt(hm[0]);
        int m = Integer.parseInt(hm[1]);
        return h < 24 && m < 60 ? LocalTime.of(h, m) : null;
    }

    static ApplicationStatus parseStatus(String s) {
        try {
            return s == null || s.isBlank() ? null : ApplicationStatus.valueOf(s.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** AI は true / "true" / "はい" などばらばらに答えるので、true と "true" だけを「はい」にする */
    static boolean isTrue(Object o) {
        return Boolean.TRUE.equals(o) || "true".equalsIgnoreCase(String.valueOf(o).trim());
    }

    /** 数字（または数字の文字列）。読めなければ 0 */
    static int toInt(Object o) {
        if (o instanceof Number n) {
            return n.doubleValue() == n.intValue() ? n.intValue() : 0;
        }
        try {
            return o == null ? 0 : Integer.parseInt(String.valueOf(o).trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private static String trim(String s) {
        return s == null ? "" : s.trim();
    }

    private static String cut(String s, int max) {
        return s.length() > max ? s.substring(0, max) : s;
    }

    // ---- AI が返す JSON の形 ----
    @JsonIgnoreProperties(ignoreUnknown = true)
    record ResultJson(String kind, String company, String position, String summaryEasy, String summaryNative,
                      List<String> todo, List<EventJson> events, String status, Object reply, String replyBy,
                      Object noReply, List<WordJson> words, List<SessionJson> sessions, ApplyJson apply) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record SessionJson(String company, Object month, Object day, String time, String format, String positions,
                       Object jlpt, Object minCourseYears, String requirement) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ApplyJson(String email, Object daysBefore, String time, String howTo) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record EventJson(String type, String title, String date, String time, Object round, String format) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record WordJson(String word, String reading, String meaning) {
    }
}
