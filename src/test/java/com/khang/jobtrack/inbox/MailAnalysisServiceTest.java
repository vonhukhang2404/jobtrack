package com.khang.jobtrack.inbox;

import com.khang.jobtrack.ai.AiClient;
import com.khang.jobtrack.ai.AiException;
import com.khang.jobtrack.entity.ApplicationStatus;
import com.khang.jobtrack.entity.User;
import com.khang.jobtrack.service.AiUsageService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import com.khang.jobtrack.ai.AiMemo;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.i18n.LocaleContextHolder;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** メールの読み取り（本物の AI は使わない） */
@ExtendWith(MockitoExtension.class)
class MailAnalysisServiceTest {

    static final LocalDate TODAY = LocalDate.of(2026, 12, 10);

    @Mock
    AiClient aiClient;

    @Mock
    AiUsageService aiUsageService;

    @Spy
    AiMemo aiMemo = new AiMemo();

    @InjectMocks
    MailAnalysisService service;

    @AfterEach
    void resetLocale() {
        LocaleContextHolder.resetLocaleContext();
    }

    @Test
    @DisplayName("AI の答えを読む：種類・予定・状況・むずかしい言葉")
    void parseNormal() {
        MailAnalysis a = service.parse("""
                {"kind":"interview","company":" ブルーウェーブ ","position":"SE","summaryEasy":"面接です","summaryNative":"",
                 "todo":["履歴書を持つ",""," "],
                 "events":[{"type":"INTERVIEW","title":"一次面接","date":"2026-12-22","time":"10:30","round":1,"format":"offline"}],
                 "status":"FIRST_INTERVIEW","reply":true,"replyBy":"2026-12-15",
                 "words":[{"word":"厳正","reading":"げんせい","meaning":"まじめに"}],"extra":1}
                """, TODAY);
        assertThat(a.kind()).isEqualTo(MailKind.INTERVIEW);
        assertThat(a.company()).isEqualTo("ブルーウェーブ");
        assertThat(a.todo()).containsExactly("履歴書を持つ");
        // AI が入れなかった返信の締切は、プログラムが足す
        assertThat(a.events()).hasSize(2);
        assertThat(a.events().get(1).type()).isEqualTo(MailAnalysis.EventType.DEADLINE);
        assertThat(a.events().get(1).title()).isEqualTo("返信の締切");
        assertThat(a.events().get(1).date()).isEqualTo(LocalDate.of(2026, 12, 15));
        MailAnalysis.Event e = a.events().get(0);
        assertThat(e.type()).isEqualTo(MailAnalysis.EventType.INTERVIEW);
        assertThat(e.date()).isEqualTo(LocalDate.of(2026, 12, 22));
        assertThat(e.time()).isEqualTo(LocalTime.of(10, 30));
        assertThat(e.format()).isEqualTo("OFFLINE");
        assertThat(a.status()).isEqualTo(ApplicationStatus.FIRST_INTERVIEW);
        assertThat(a.replyNeeded()).isTrue();
        assertThat(a.replyBy()).isEqualTo(LocalDate.of(2026, 12, 15));
        assertThat(a.words()).hasSize(1);
    }

    @Test
    @DisplayName("返信の締切：同じ日の締切があれば足さない・返信不要（送信専用）なら足さない")
    void replyDeadlineNotDuplicated() {
        MailAnalysis a = service.parse("""
                {"kind":"INFO_SESSION","company":"A社","events":[
                  {"type":"DEADLINE","title":"参加の返信","date":"2026-12-16","time":"17:00"}],
                 "reply":true,"replyBy":"2026-12-16"}
                """, TODAY);
        assertThat(a.events()).hasSize(1);
        assertThat(a.events().get(0).title()).isEqualTo("参加の返信");
        MailAnalysis b = service.parse("""
                {"kind":"NOTICE","events":[],"reply":true,"replyBy":"2026-12-16","noReply":true}
                """, TODAY);
        assertThat(b.events()).isEmpty();
        assertThat(service.buildPrompt("x", TODAY, null)).contains("必ず DEADLINE").contains("候補日の日時も書いて");
        // カタカナの言葉にはふりがなを付けない
        MailAnalysis c = service.parse("""
                {"kind":"OTHER","words":[{"word":"マイページ","reading":"まいぺーじ","meaning":"自分の画面"},
                  {"word":"先着順","reading":"せんちゃくじゅん","meaning":"早い順"}]}
                """, TODAY);
        assertThat(c.words().get(0).reading()).isEmpty();
        assertThat(c.words().get(1).reading()).isEqualTo("せんちゃくじゅん");
    }

    @Test
    @DisplayName("メールに年が書いていない日付は、年をプログラムで決める（AI が来年・今年のどちらを返しても同じ）")
    void fixYearWhenMailHasNoYear() {
        String json = """
                {"kind":"INFO_SESSION","company":"H社","events":[
                  {"type":"EVENT","title":"説明会①","date":"2027-11-12","time":"17:30"},
                  {"type":"EVENT","title":"説明会②","date":"2026-01-15","time":"10:00"}],
                 "reply":true,"replyBy":"2027-11-10"}
                """;
        // 今日 2026-12-10：11/12 は 28 日前（終わった）、1/15 は来年
        MailAnalysis a = service.parse(json, TODAY, "説明会① 11/12(木) 17:30 締切 11/10\n説明会② 1/15 10:00");
        assertThat(a.events().get(0).date()).isEqualTo(LocalDate.of(2026, 11, 12));
        assertThat(a.events().get(1).date()).isEqualTo(LocalDate.of(2027, 1, 15));
        assertThat(a.replyBy()).isEqualTo(LocalDate.of(2026, 11, 10));
        // メールに年が書いてあれば（全角でも）、AI の日付をそのまま使う
        MailAnalysis b = service.parse(json, TODAY, "２０２７年11月12日（金）に開催");
        assertThat(b.events().get(0).date()).isEqualTo(LocalDate.of(2027, 11, 12));
    }

    @Test
    @DisplayName("説明会の一覧：AI が申込締切・申込先・時刻を読み落としても、メールの文から補う")
    void fillApplyAndTimeFromMail() {
        String json = """
                {"kind":"SESSION_LIST","sessions":[
                  {"company":"KDDIアイレット","month":12,"day":15,"time":"16:00","format":"OFFLINE"},
                  {"company":"TISシステムサービス","month":1,"day":29,"format":"ONLINE"}],
                 "apply":{"email":"","daysBefore":null,"time":"","howTo":"メールで申し込む"}}
                """;
        String mail = """
                ③ 12/15(火)16：00～17：00　対面(学内) 実施　KDDIアイレット様
                ⑨1/29(金)15：30～　オンライン実施　TISシステムサービス様
                ②メール（comp_shinro@ecc.ac.jp）に「学籍番号＋クラス名＋名前＋企業名」を記載して申し込む
                ■申込締切：原則、開催日の1週間前15:30まで
                """;
        MailAnalysis a = service.parse(json, TODAY, mail);
        assertThat(a.apply().daysBefore()).isEqualTo(7);
        assertThat(a.apply().time()).isEqualTo(java.time.LocalTime.of(15, 30));
        assertThat(a.apply().email()).isEqualTo("comp_shinro@ecc.ac.jp");
        assertThat(a.apply().howTo()).isEqualTo("メールで申し込む");
        assertThat(a.sessions().get(1).time()).isEqualTo(java.time.LocalTime.of(15, 30));
        // 12/15 の 1 週間前 15:30 → 12/8 15:30
        assertThat(a.apply().deadlineOf(a.sessions().get(0))).isEqualTo(java.time.LocalDateTime.of(2026, 12, 8, 15, 30));

        // AI が読めた値は変えない・ふつうのメール（一覧でない）には何もしない
        MailAnalysis b = service.parse("""
                {"kind":"SESSION_LIST","sessions":[{"company":"A社","month":1,"day":20,"time":"10:00"}],
                 "apply":{"email":"a@example.com","daysBefore":3,"time":"12:00"}}
                """, TODAY, mail);
        assertThat(b.apply().daysBefore()).isEqualTo(3);
        assertThat(b.apply().email()).isEqualTo("a@example.com");
        MailAnalysis c = service.parse("""
                {"kind":"INFO_SESSION","company":"B社"}
                """, TODAY, mail);
        assertThat(c.apply()).isNull();
    }

    @Test
    @DisplayName("おかしな値は捨てる：知らない種類・読めない日付・範囲外の年・ありえない時刻・回数")
    void parseJunk() {
        MailAnalysis a = service.parse("""
                {"kind":"SPAM","status":"HIRED","reply":"yes","replyBy":"明日",
                 "events":[{"type":"PARTY","title":"","date":"2026-12-20","time":"25:00","round":99,"format":"PHONE"},
                           {"type":"EVENT","title":"x","date":"12月20日"},
                           {"type":"EVENT","title":"y","date":"2999-01-01"},
                           null]}
                """, TODAY);
        assertThat(a.kind()).isEqualTo(MailKind.OTHER);
        assertThat(a.status()).isNull();
        assertThat(a.replyBy()).isNull();
        assertThat(a.summaryEasy()).isEmpty();
        assertThat(a.events()).hasSize(1);
        MailAnalysis.Event e = a.events().get(0);
        assertThat(e.type()).isEqualTo(MailAnalysis.EventType.DEADLINE);   // 知らない種類は締切
        assertThat(e.title()).isEqualTo("締切");
        assertThat(e.time()).isNull();
        assertThat(e.round()).isEqualTo(1);
        assertThat(e.format()).isEmpty();
    }

    @Test
    @DisplayName("長すぎる文字列は切る・件数の上限")
    void parseLimits() {
        String longName = "あ".repeat(300);
        StringBuilder events = new StringBuilder();
        for (int i = 0; i < 9; i++) {
            events.append(i == 0 ? "" : ",").append("{\"type\":\"EVENT\",\"title\":\"e").append(i).append("\",\"date\":\"2026-12-2").append(i).append("\"}");
        }
        MailAnalysis a = service.parse("{\"company\":\"" + longName + "\",\"todo\":[\"a\",\"b\",\"c\",\"d\",\"e\",\"f\"],\"events\":[" + events + "]}", TODAY);
        assertThat(a.company()).hasSize(100);
        assertThat(a.todo()).hasSize(MailAnalysisService.MAX_TODO);
        assertThat(a.events()).hasSize(MailAnalysisService.MAX_EVENTS);
    }

    @Test
    @DisplayName("AI の形のゆれ：配列の代わりに1つ、数字が文字列")
    void parseLoose() {
        MailAnalysis a = service.parse("""
                {"kind":"INTERVIEW","todo":"返信する","reply":"true",
                 "events":{"type":"INTERVIEW","title":"二次面接","date":"2026-12-22","round":"2"}}
                """, TODAY);
        assertThat(a.todo()).containsExactly("返信する");
        assertThat(a.replyNeeded()).isTrue();
        assertThat(a.events()).hasSize(1);
        assertThat(a.events().get(0).round()).isEqualTo(2);
    }

    @Test
    @DisplayName("壊れた答えは覚えない（次はもう一度 AI を呼ぶ）")
    void brokenNotRemembered() {
        User user = new User();
        when(aiClient.generateJson(anyString())).thenReturn("こわれた答え", "{\"kind\":\"OTHER\"}");
        assertThatThrownBy(() -> service.analyze(user, "メール", TODAY)).isInstanceOf(AiException.class);
        assertThat(service.analyze(user, "メール", TODAY).kind()).isEqualTo(MailKind.OTHER);
        verify(aiClient, times(2)).generateJson(anyString());
    }

    @Test
    @DisplayName("送信専用のメール：reply が true でも「返信が必要」にしない。お知らせは登録するものがない")
    void noReplyNotice() {
        MailAnalysis a = service.parse("""
                {"kind":"NOTICE","company":"","reply":true,"noReply":true,"todo":["キャリアマップにログインして読む"],"events":[]}
                """, TODAY);
        assertThat(a.kind()).isEqualTo(MailKind.NOTICE);
        assertThat(a.noReply()).isTrue();
        assertThat(a.replyNeeded()).isFalse();
        assertThat(a.hasSomethingToSave()).isFalse();
    }

    @Test
    @DisplayName("説明会の一覧：年はコードで決める（終わったものは今年、先のものは来年）、様を取る、変なメールアドレスは捨てる")
    void sessionList() {
        MailAnalysis a = service.parse("""
                {"kind":"SESSION_LIST","sessions":[
                  {"company":"オムロン様","month":12,"day":7,"time":"11:00","format":"online","jlpt":2},
                  {"company":"ミライト・ワン 様","month":"1","day":"15","time":"15:30","format":"OFFLINE","jlpt":"2","minCourseYears":4},
                  {"company":"日付なし","month":2,"day":30},
                  {"company":"","month":1,"day":20},
                  {"company":"レベルおかしい","month":1,"day":21,"jlpt":9,"minCourseYears":99}],
                 "apply":{"email":"javascript:alert(1)","daysBefore":7,"time":"15:30","howTo":"メールで申し込む"}}
                """, TODAY);
        assertThat(a.kind()).isEqualTo(MailKind.SESSION_LIST);
        assertThat(a.sessions()).extracting(MailAnalysis.Session::company).containsExactly("オムロン", "ミライト・ワン", "レベルおかしい");
        assertThat(a.sessions().get(0).date()).isEqualTo(LocalDate.of(2026, 12, 7));
        assertThat(a.sessions().get(0).format()).isEqualTo("ONLINE");
        assertThat(a.sessions().get(1).date()).isEqualTo(LocalDate.of(2027, 1, 15));
        assertThat(a.sessions().get(1).minCourseYears()).isEqualTo(4);
        assertThat(a.sessions().get(2).jlpt()).isNull();
        assertThat(a.sessions().get(2).minCourseYears()).isNull();
        assertThat(a.apply().email()).isEmpty();
        assertThat(a.apply().daysBefore()).isEqualTo(7);
        assertThat(a.apply().time()).isEqualTo(LocalTime.of(15, 30));
    }

    @Test
    @DisplayName("年の決め方：今日の60日前〜305日後に入る年")
    void inferYear() {
        assertThat(MailAnalysisService.inferDate(12, 7, TODAY)).isEqualTo(LocalDate.of(2026, 12, 7));
        assertThat(MailAnalysisService.inferDate(1, 15, TODAY)).isEqualTo(LocalDate.of(2027, 1, 15));
        assertThat(MailAnalysisService.inferDate(10, 20, TODAY)).isEqualTo(LocalDate.of(2026, 10, 20));   // 52日前
        assertThat(MailAnalysisService.inferDate(9, 1, TODAY)).isEqualTo(LocalDate.of(2027, 9, 1));      // 遠い過去より来年
        assertThat(MailAnalysisService.inferDate(2, 30, TODAY)).isNull();
        assertThat(MailAnalysisService.inferDate(0, 0, TODAY)).isNull();
    }

    @Test
    @DisplayName("JSON でなければエラー")
    void parseBroken() {
        assertThatThrownBy(() -> service.parse("ごめんなさい", TODAY)).isInstanceOf(AiException.class);
        assertThatThrownBy(() -> service.parse("null", TODAY)).isInstanceOf(AiException.class);
    }

    @Test
    @DisplayName("空・長すぎるメールは AI を呼ばない（回数も使わない）")
    void rejectBeforeAi() {
        User user = new User();
        assertThatThrownBy(() -> service.analyze(user, "  ", TODAY)).isInstanceOf(AiException.class);
        assertThatThrownBy(() -> service.analyze(user, "a".repeat(20001), TODAY)).isInstanceOf(AiException.class);
        verify(aiUsageService, never()).consume(user);
        verify(aiClient, never()).generateJson(anyString());
    }

    @Test
    @DisplayName("母語の要約は画面の言語に合わせる（日本語の画面では作らない）")
    void nativeLanguageFollowsUi() {
        LocaleContextHolder.setLocale(Locale.forLanguageTag("vi"));
        assertThat(MailAnalysisService.nativeLanguage()).isEqualTo("ベトナム語");
        assertThat(service.buildPrompt("本文", TODAY, MailAnalysisService.nativeLanguage())).contains("summaryNative: ベトナム語");
        LocaleContextHolder.setLocale(Locale.JAPANESE);
        assertThat(MailAnalysisService.nativeLanguage()).isNull();
        assertThat(service.buildPrompt("本文", TODAY, null)).contains("summaryNative は空文字");
    }

    @Test
    @DisplayName("読めたら回数を1回使う")
    void analyzeConsumes() {
        User user = new User();
        when(aiClient.generateJson(anyString())).thenReturn("{\"kind\":\"OFFER\",\"summaryEasy\":\"内定です\"}");
        MailAnalysis a = service.analyze(user, "内定のお知らせ", TODAY);
        assertThat(a.kind()).isEqualTo(MailKind.OFFER);
        verify(aiUsageService).consume(user);
        // 同じメールをもう一度：AI も回数も使わない（展示会で例のメールを何度も試すため）
        assertThat(service.analyze(user, "内定のお知らせ", TODAY).kind()).isEqualTo(MailKind.OFFER);
        verify(aiUsageService, times(1)).consume(user);
        verify(aiClient, times(1)).generateJson(anyString());
        // 違うメールなら呼ぶ
        service.analyze(user, "別のメール", TODAY);
        verify(aiClient, times(2)).generateJson(anyString());
    }
}
