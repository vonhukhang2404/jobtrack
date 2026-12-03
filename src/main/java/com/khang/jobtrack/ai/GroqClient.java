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

    /** baseUrl は通常 Groq。テストでは手元の偽サーバーに向けられるように設定にしている */
    public GroqClient(@Value("${groq.api-key:}") String apiKey,
                      @Value("${groq.model}") String model,
                      @Value("${groq.base-url:https://api.groq.com/openai/v1}") String baseUrl) {
        this.apiKey = apiKey;
        this.model = model;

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

        // {"model":..., "messages":[{"role":"user","content":prompt}], "temperature":0,
        //  "response_format":{"type":"json_object"}}
        // ※ JSONモードでは、プロンプトに「JSON」という単語が必要
        Map<String, Object> body = Map.of(
                "model", model,
                "messages", List.of(Map.of("role", "user", "content", prompt)),
                "temperature", 0,
                "max_completion_tokens", 8192, // 資料の取り込みなど、回答が長くなる場合に途中で切れないように
                "response_format", Map.of("type", "json_object")
        );

        ChatResponse response;
        try {
            response = restClient.post()
                    .uri("/chat/completions")
                    .header("Authorization", "Bearer " + apiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(ChatResponse.class);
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

    // ---- 応答JSONのうち、必要な部分だけを受け取る record ----
    @JsonIgnoreProperties(ignoreUnknown = true)
    record ChatResponse(List<Choice> choices) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Choice(Message message) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Message(String content) {}
}
