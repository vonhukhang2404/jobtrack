package com.khang.jobtrack.mail;

import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** BREVO_API_KEY と MAIL_FROM があれば Brevo で送信、なければログに出すだけ */
@Configuration
public class MailConfig {

    @Bean
    public MailService mailService(@Value("${mail.brevo.api-key:}") String apiKey,
                                   @Value("${mail.from:}") String from,
                                   @Value("${mail.from-name:JobTrack}") String fromName) {
        if (apiKey.isBlank() || from.isBlank()) {
            LoggerFactory.getLogger(MailConfig.class)
                    .warn("BREVO_API_KEY / MAIL_FROM が未設定のため、メールは送信せずログに出します");
            return new LoggingMailService();
        }
        return new BrevoMailService(apiKey, from, fromName);
    }
}
