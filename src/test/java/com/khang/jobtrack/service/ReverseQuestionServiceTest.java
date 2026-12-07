package com.khang.jobtrack.service;

import com.khang.jobtrack.ai.AiException;
import com.khang.jobtrack.ai.ReverseQuestions;
import com.khang.jobtrack.entity.AiResultType;
import com.khang.jobtrack.entity.Application;
import com.khang.jobtrack.entity.Company;
import com.khang.jobtrack.entity.User;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/** 説明会で聞く質問（逆質問）のテスト（本物の AI は呼ばない） */
@ExtendWith(MockitoExtension.class)
class ReverseQuestionServiceTest {

    @Mock
    ApplicationService applicationService;

    @Mock
    AiResultCacheService aiCache;

    @InjectMocks
    ReverseQuestionService service;

    private Application application(String jd) {
        Company c = new Company();
        c.setName("株式会社ミナトソフト");
        c.setIndustry("受託開発");
        c.setMemo("【留学生の条件】留学生歓迎");
        Application a = new Application();
        a.setCompany(c);
        a.setPosition("プログラマー");
        a.setJdText(jd);
        return a;
    }

    @Test
    @DisplayName("求人票がなくても、企業名・業界・企業メモでプロンプトを作る")
    void promptWithoutJd() {
        String prompt = service.buildPrompt(application(null), List.of());
        assertThat(prompt)
                .contains("企業名：株式会社ミナトソフト", "業界：受託開発", "職種：プログラマー", "留学生歓迎")
                .contains("求人票：\n（登録されていません）")
                .contains("給与・休日・残業など、条件だけを聞く質問は避けて")
                .doesNotContain("すでに考えたので");
    }

    @Test
    @DisplayName("「別の質問を作る」では、前の質問をプロンプトに入れる")
    void promptWithExcluded() {
        assertThat(service.buildPrompt(application("Java"), List.of("研修の内容を教えてください。")))
                .contains("すでに考えたので").contains("- 研修の内容を教えてください。");
    }

    @Test
    @DisplayName("AI の結果を読む：空の質問は捨て、最大 5 件、避ける質問は最大 3 件")
    void parse() {
        String json = """
                {"questions":[
                  {"question":" Q1 ","why":" 意欲が伝わる "},{"question":""},{"question":"Q2"},{"question":"Q3"},
                  {"question":"Q4"},{"question":"Q5"},{"question":"Q6"}],
                 "avoid":["給料はいくらですか → 条件だけ", "", "A2", "A3", "A4"]}
                """;
        ReverseQuestions r = service.parse(json);
        assertThat(r.questions()).hasSize(5);
        assertThat(r.questions().get(0)).isEqualTo(new ReverseQuestions.Item("Q1", "意欲が伝わる"));
        assertThat(r.questions().get(1).why()).isEmpty();
        assertThat(r.avoid()).containsExactly("給料はいくらですか → 条件だけ", "A2", "A3");
    }

    @Test
    @DisplayName("JSON が読めない・質問が 0 件ならエラー")
    void parseErrors() {
        assertThatThrownBy(() -> service.parse("not json")).isInstanceOf(AiException.class);
        assertThatThrownBy(() -> service.parse("{\"questions\":[]}")).isInstanceOf(AiException.class);
    }

    @Test
    @DisplayName("自分の応募だけ。キャッシュ（想定質問と同じ種類）を通して AI を呼ぶ")
    void generateUsesCache() {
        User user = new User();
        Application a = application("Java");
        when(applicationService.findOwned(user, 7L)).thenReturn(a);
        when(aiCache.getOrGenerate(eq(a), eq(AiResultType.QUESTIONS), anyString()))
                .thenReturn("{\"questions\":[{\"question\":\"Q\",\"why\":\"W\"}]}");

        ReverseQuestions r = service.generate(user, 7L, null);
        assertThat(r.questions()).extracting(ReverseQuestions.Item::question).containsExactly("Q");
        assertThat(r.avoid()).isEmpty();
    }
}
