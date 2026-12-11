package com.khang.jobtrack.ai;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Groq API（OpenAI互換の Chat Completions）を呼び出す。
 * ai.provider=groq のとき（初期設定）に使われる。
 *
 * 無料プランは「モデルごと」に 1 日・1 分の回数の上限がある。
 * 上限（429）に当たったら、予備のモデル（GROQ_FALLBACK_MODELS）で自動でやり直す。
 * 上限に当たったモデルは Retry-After の間（なければ 1 分、長くても 1 時間）使わない。
 */
@Component
@ConditionalOnProperty(name = "ai.provider", havingValue = "groq", matchIfMissing = true)
public class GroqClient implements AiClient {

    private static final Duration DEFAULT_COOL_DOWN = Duration.ofMinutes(1);
    private static final Duration MAX_COOL_DOWN = Duration.ofHours(1);

    private final RestClient restClient;
    private final String apiKey;
    /** 使う順番（1 つ目がメイン、2 つ目以降が予備） */
    private final List<String> models;
    /**
     * gpt-oss の「考える量」（low / medium / high、空なら送らない）。
     * このアプリは文章から情報を取り出すだけなので low で十分（年・締切・判定はコードで計算する）。
     * low にすると返事が速くなる。
     */
    private final String reasoningEffort;
    /** Groq が reasoning_effort を受け付けなかったら、それからは送らない（AI が使えなくならないように） */
    private final java.util.concurrent.atomic.AtomicBoolean effortRejected = new java.util.concurrent.atomic.AtomicBoolean();
    /** 上限に当たったモデル → この時刻までは使わない */
    private final Map<String, Instant> coolingUntil = new ConcurrentHashMap<>();
    private final Clock clock;

    /** baseUrl は通常 Groq。テストでは手元の偽サーバーに向けられるように設定にしている */
    @Autowired
    public GroqClient(@Value("${groq.api-key:}") String apiKey,
                      @Value("${groq.model}") String model,
                      @Value("${groq.base-url:https://api.groq.com/openai/v1}") String baseUrl,
                      @Value("${groq.reasoning-effort:low}") String reasoningEffort,
                      @Value("${groq.fallback-models:}") String fallbackModels,
                      Clock clock) {
        this.apiKey = apiKey;
        List<String> all = new ArrayList<>();
        all.add(model.strip());
        for (String m : fallbackModels.split(",")) {
            if (!m.isBlank() && !all.contains(m.strip())) {
                all.add(m.strip());
            }
        }
        this.models = List.copyOf(all);
        this.reasoningEffort = List.of("low", "medium", "high").contains(reasoningEffort) ? reasoningEffort : "";
        this.clock = clock;

        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(60));

        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(factory)
                .build();
    }

    /** テスト用（予備のモデルなし） */
    GroqClient(String apiKey, String model, String baseUrl, String reasoningEffort) {
        this(apiKey, model, baseUrl, reasoningEffort, "", Clock.systemUTC());
    }

    @Override
    public String generateJson(String prompt) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new AiException("ai.error.noKey", "GROQ_API_KEY");
        }
        Instant now = clock.instant();
        AiException last = null;
        for (String model : models) {
            Instant until = coolingUntil.get(model);
            if (until != null && now.isBefore(until)) {
                continue; // 上限に当たったばかりのモデルは飛ばす
            }
            try {
                return generateWith(model, prompt);
            } catch (HttpClientErrorException.TooManyRequests e) {
                coolingUntil.put(model, now.plus(coolDown(e)));
                last = new AiException("ai.error.rateLimit", e);
            }
        }
        throw last != null ? last : new AiException("ai.error.rateLimit");
    }

    /** 1 つのモデルで呼ぶ。429 だけはそのまま投げて、呼び出し元が次のモデルに切り替える */
    private String generateWith(String model, String prompt) {
        boolean withEffort = usesEffort(model) && !effortRejected.get();
        ChatResponse response;
        try {
            response = call(model, prompt, withEffort);
        } catch (HttpClientErrorException.TooManyRequests e) {
            throw e;
        } catch (HttpClientErrorException.BadRequest e) {
            if (!withEffort) {
                throw new AiException("ai.error.rejected", e, "400");
            }
            // reasoning_effort が原因かもしれないので、付けずにもう一度（次からは付けない）
            effortRejected.set(true);
            try {
                response = call(model, prompt, false);
            } catch (HttpClientErrorException.TooManyRequests e2) {
                throw e2;
            } catch (HttpClientErrorException e2) {
                throw new AiException("ai.error.rejected", e2, String.valueOf(e2.getStatusCode().value()));
            } catch (RestClientException e2) {
                throw new AiException("ai.error.connect", e2);
            }
        } catch (HttpClientErrorException e) {
            throw new AiException("ai.error.rejected", e, String.valueOf(e.getStatusCode().value()));
        } catch (RestClientException e) {
            throw new AiException("ai.error.connect", e);
        }

        // choices[0].message.content を取り出す
        if (response == null || response.choices() == null || response.choices().isEmpty()
                || response.choices().get(0).message() == null) {
            throw new AiException("ai.error.empty");
        }
        return response.choices().get(0).message().content();
    }

    private boolean usesEffort(String model) {
        return !reasoningEffort.isEmpty() && model.startsWith("openai/gpt-oss");
    }

    /** Retry-After（秒）があればその間、なければ 1 分。長すぎる値は 1 時間まで */
    static Duration coolDown(HttpClientErrorException e) {
        String header = e.getResponseHeaders() == null ? null : e.getResponseHeaders().getFirst("Retry-After");
        if (header != null) {
            try {
                Duration d = Duration.ofSeconds((long) Math.ceil(Double.parseDouble(header.strip())));
                if (!d.isNegative() && !d.isZero()) {
                    return d.compareTo(MAX_COOL_DOWN) > 0 ? MAX_COOL_DOWN : d;
                }
            } catch (NumberFormatException ignored) {
                // 日付の形式などは使わない
            }
        }
        return DEFAULT_COOL_DOWN;
    }

    /**
     * {"model":..., "messages":[{"role":"user","content":prompt}], "temperature":0,
     *  "response_format":{"type":"json_object"}, "reasoning_effort":"low"}
     * ※ JSONモードでは、プロンプトに「JSON」という単語が必要
     */
    private ChatResponse call(String model, String prompt, boolean withEffort) {
        Map<String, Object> body = new java.util.LinkedHashMap<>();
        body.put("model", model);
        body.put("messages", List.of(Map.of("role", "user", "content", prompt)));
        body.put("temperature", 0);
        body.put("max_completion_tokens", 8192); // 説明会の一覧など、回答が長くなる場合に途中で切れないように
        body.put("response_format", Map.of("type", "json_object"));
        if (withEffort) {
            body.put("reasoning_effort", reasoningEffort);
        }
        return restClient.post()
                .uri("/chat/completions")
                .header("Authorization", "Bearer " + apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(ChatResponse.class);
    }

    List<String> models() {
        return models;
    }

    boolean effortRejected() {
        return effortRejected.get();
    }

    // ---- 応答JSONのうち、必要な部分だけを受け取る record ----
    @JsonIgnoreProperties(ignoreUnknown = true)
    record ChatResponse(List<Choice> choices) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Choice(Message message) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Message(String content) {}
}
