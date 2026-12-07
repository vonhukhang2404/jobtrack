package com.khang.jobtrack.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.khang.jobtrack.ai.AiException;
import com.khang.jobtrack.ai.ReverseQuestions;
import com.khang.jobtrack.entity.AiResultType;
import com.khang.jobtrack.entity.Application;
import com.khang.jobtrack.entity.Company;
import com.khang.jobtrack.entity.User;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.List;

/**
 * 説明会の質疑応答で「自分から聞く質問」（逆質問）を AI で作る。
 * 求人票がまだなくても作れる（説明会は求人票より先のことが多い）：企業名・業界・職種・企業メモを使う。
 *
 * AI の結果のキャッシュは、種類 QUESTIONS（想定質問と同じ）で保存する。
 * キャッシュはプロンプトの全文で探すので、想定質問の結果とまざることはない。
 * （種類を増やすと DB の CHECK 制約の変更が必要になり、本番の DB を先に変えないとデプロイできないため）
 */
@Service
public class ReverseQuestionService {

    public static final int MAX_QUESTIONS = 5;
    public static final int MAX_AVOID = 3;

    private final ApplicationService applicationService;
    private final AiResultCacheService aiCache;
    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    public ReverseQuestionService(ApplicationService applicationService, AiResultCacheService aiCache) {
        this.applicationService = applicationService;
        this.aiCache = aiCache;
    }

    public ReverseQuestions generate(User user, Long applicationId, List<String> excluded) {
        Application application = applicationService.findOwned(user, applicationId); // 他人の応募なら404
        String prompt = buildPrompt(application, excluded);
        String json = aiCache.getOrGenerate(application, AiResultType.QUESTIONS, prompt);
        return parse(json);
    }

    /**
     * プロンプトの考え方：
     * - 立場は「日本の新卒採用にくわしいキャリアアドバイザー」。聞く側（学生）のための質問を作らせる
     * - HP を見れば分かること、条件（給与・休日）だけの質問は、説明会では印象がよくない → 避けさせ、聞き方の工夫を指示
     * - 留学生が本当に気になること（日本語の支援、外国籍社員の活躍）を、失礼のない聞き方で 1 つ入れる
     * - 「聞かないほうがよい質問」も理由つきで出す：日本の就活に慣れていない人がつまずきやすいところ
     * - 資料にない事実を決めつけない（企業の制度など）
     */
    public String buildPrompt(Application application, List<String> excluded) {
        Company c = application.getCompany();
        return """
                あなたは日本の新卒採用にくわしいキャリアアドバイザーです。
                次の企業の会社説明会に参加する学生（日本で就職活動をしている留学生。新卒）が、質疑応答の時間に企業へ聞くとよい質問（逆質問）を5つ作ってください。

                ルール：
                - 企業のホームページや説明会の資料を見れば分かること（事業内容、所在地、社員数など）を聞く質問は作らないでください。
                - 給与・休日・残業など、条件だけを聞く質問は避けてください。働き方を知りたいときは「若手社員の1日の流れ」のように聞き方を工夫してください。
                - 入社への意欲が伝わる質問（入社までに勉強しておくとよいこと、研修、若手が活躍している例 など）を入れてください。
                - 留学生として気になること（日本語のサポート、外国籍の社員の活躍 など）を、失礼のない聞き方で1つ入れてください。
                - 質問は、説明会でそのまま使える丁寧な日本語（です・ます）にしてください。1つの質問で聞くことは1つにしてください。
                - why は、その質問をするとよい理由を、やさしい日本語で1文で書いてください。
                - avoid は、この説明会では聞かないほうがよい質問の例を2つ、「質問の例 → 理由」の形で短く書いてください。
                - 下の情報にない事実（企業の制度など）を決めつけないでください。

                回答は次の形式の JSON だけを返してください。説明文は不要です。
                {"questions":[{"question":"質問","why":"聞くとよい理由"}],"avoid":["質問の例 → 理由"]}

                企業名：%s
                業界：%s
                職種：%s

                企業のメモ：
                %s

                求人票：
                %s
                """.formatted(c.getName(), orNone(c.getIndustry()), application.getPosition(),
                orNone(c.getMemo()), orNone(application.getJdText()))
                + formatExcluded(excluded);
    }

    // 「別の質問を作る」：前に出た質問とは違うものを作らせる（想定質問と同じしくみ）
    String formatExcluded(List<String> excluded) {
        List<String> list = InterviewQuestionService.cleanExcluded(excluded);
        if (list.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder("\n次の質問はすでに考えたので、これらとは違う質問を作ってください：\n");
        list.forEach(q -> sb.append("- ").append(q).append('\n'));
        return sb.toString();
    }

    /**
     * AI の回答（JSON）を読む。
     * - JSON として読めない → AiException
     * - question が空のものは捨てる。最大 5 件。1 件もなければ AiException
     * - avoid は空でもよい（最大 3 件）
     */
    public ReverseQuestions parse(String json) {
        ResultJson root;
        try {
            root = jsonMapper.readValue(json, ResultJson.class);
        } catch (JacksonException e) {
            throw new AiException("ai.error.parse", e);
        }
        List<ReverseQuestions.Item> questions = new ArrayList<>();
        if (root != null && root.questions() != null) {
            for (ItemJson item : root.questions()) {
                if (item == null || item.question() == null || item.question().isBlank()) {
                    continue;
                }
                questions.add(new ReverseQuestions.Item(item.question().trim(), item.why() == null ? "" : item.why().trim()));
                if (questions.size() >= MAX_QUESTIONS) {
                    break;
                }
            }
        }
        if (questions.isEmpty()) {
            throw new AiException("ai.error.questionsFailed");
        }
        List<String> avoid = new ArrayList<>();
        if (root.avoid() != null) {
            root.avoid().stream().filter(a -> a != null && !a.isBlank()).map(String::trim)
                    .limit(MAX_AVOID).forEach(avoid::add);
        }
        return new ReverseQuestions(questions, avoid);
    }

    private static String orNone(String s) {
        return s == null || s.isBlank() ? "（登録されていません）" : s;
    }

    // ---- AI が返す JSON の形 ----
    @JsonIgnoreProperties(ignoreUnknown = true)
    record ResultJson(List<ItemJson> questions, List<String> avoid) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record ItemJson(String question, String why) {
    }
}
