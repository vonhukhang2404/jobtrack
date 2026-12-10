package com.khang.jobtrack.ai;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * Groq API（OpenAI互換の Chat Completions）を呼び出す。
 * ai.provider=groq のとき（初期設定）に使われる。
 */
@Component
@ConditionalOnProperty(name = "ai.provider", havingValue = "groq", matchIfMissing = true)
public class GroqClient implements AiClient {

    private final RestClient restClient;
    private final String apiKey;
    private final String model;
    /**
     * gpt-oss の「考える量」（low / medium / high、空なら送らない）。
     * このアプリは文章から情報を取り出すだけなので low で十分（年・締切・判定はコードで計算する）。
     * low にすると返事が速くなる。
     */
    private final String reasoningEffort;
    /** Groq が reasoning_effort を受け付けなかったら、それからは送らない（AI が使えなくならないように） */
    private final java.util.concurrent.atomic.AtomicBoolean effortRejected = new java.util.concurrent.atomic.AtomicBoolean();

    /** baseUrl は通常 Groq。テストでは手元の偽サーバーに向けられるように設定にしている */
    public GroqClient(@Value("${groq.api-key:}") String apiKey,
                      @Value("${groq.model}") String model,
                      @Value("${groq.base-url:https://api.groq.com/openai/v1}") String baseUrl,
                      @Value("${groq.reasoning-effort:low}") String reasoningEffort) {
        this.apiKey = apiKey;
        this.model = model;
        this.reasoningEffort = model.startsWith("openai/gpt-oss") && List.of("low", "medium", "high").contains(reasoningEffort)
                ? reasoningEffort : "";

        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(60));

        this.restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(factory)
                .build();
    }

    @Override
    public String generateJson(String prompt) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new AiException("ai.error.noKey", "GROQ_API_KEY");
        }

        ChatResponse response;
        boolean withEffort = !reasoningEffort.isEmpty() && !effortRejected.get();
        try {
            response = call(prompt, withEffort);
        } catch (HttpClientErrorException.BadRequest e) {
            if (!withEffort) {
                throw new AiException("ai.error.rejected", e, "400");
            }
            // reasoning_effort が原因かもしれないので、付けずにもう一度（次からは付けない）
            effortRejected.set(true);
            try {
                response = call(prompt, false);
            } catch (HttpClientErrorException e2) {
                throw new AiException("ai.error.rejected", e2, String.valueOf(e2.getStatusCode().value()));
            } catch (RestClientException e2) {
                throw new AiException("ai.error.connect", e2);
            }
        } catch (HttpClientErrorException.TooManyRequests e) {
            throw new AiException("ai.error.rateLimit", e);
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

    /**
     * {"model":..., "messages":[{"role":"user","content":prompt}], "temperature":0,
     *  "response_format":{"type":"json_object"}, "reasoning_effort":"low"}
     * ※ JSONモードでは、プロンプトに「JSON」という単語が必要
     */
    private ChatResponse call(String prompt, boolean withEffort) {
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
