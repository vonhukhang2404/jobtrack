package com.khang.jobtrack.mail;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * Brevo（旧 Sendinblue）の HTTP API でメールを送る。無料プラン：1日 300 通。
 * SMTP ではなく HTTPS（443）を使うので、Vercel など外向きのポートが制限された環境でも送れる。
 */
public class BrevoMailService implements MailService {

    private static final Logger log = LoggerFactory.getLogger(BrevoMailService.class);

    private final RestClient restClient;
    private final String apiKey;
    private final String fromEmail;
    private final String fromName;

    public BrevoMailService(String apiKey, String fromEmail, String fromName) {
        this.apiKey = apiKey;
        this.fromEmail = fromEmail;
        this.fromName = fromName;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(Duration.ofSeconds(15));
        this.restClient = RestClient.builder().baseUrl("https://api.brevo.com/v3").requestFactory(factory).build();
    }

    @Override
    public void send(String to, String toName, String subject, String text) {
        Map<String, Object> body = Map.of(
                "sender", Map.of("email", fromEmail, "name", fromName),
                "to", List.of(Map.of("email", to, "name", toName == null ? to : toName)),
                "subject", subject,
                "textContent", text
        );
        try {
            restClient.post().uri("/smtp/email")
                    .header("api-key", apiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientException e) {
            // 宛先のアドレスはログに出さない（個人情報）
            log.error("Brevo: メールを送れませんでした: {}", e.getMessage());
            throw new MailException(e);
        }
    }
}
