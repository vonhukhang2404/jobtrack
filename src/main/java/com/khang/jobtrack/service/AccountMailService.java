package com.khang.jobtrack.service;

import com.khang.jobtrack.common.Messages;
import com.khang.jobtrack.config.AppProperties;
import com.khang.jobtrack.entity.TokenType;
import com.khang.jobtrack.entity.User;
import com.khang.jobtrack.mail.MailService;
import org.springframework.stereotype.Service;

import java.util.Locale;

/** 会員登録の確認・パスワード再設定のメール（本人が選んだ言語で） */
@Service
public class AccountMailService {

    private final MailService mailService;
    private final TokenService tokenService;
    private final Messages messages;
    private final AppProperties appProperties;

    public AccountMailService(MailService mailService, TokenService tokenService, Messages messages,
                              AppProperties appProperties) {
        this.mailService = mailService;
        this.tokenService = tokenService;
        this.messages = messages;
        this.appProperties = appProperties;
    }

    public void sendVerification(User user) {
        String token = tokenService.issue(user, TokenType.VERIFY_EMAIL);
        String link = appProperties.baseUrl() + "/verify?token=" + token;
        send(user, "mail.verify.subject", "mail.verify.body", link);
    }

    public void sendPasswordReset(User user) {
        String token = tokenService.issue(user, TokenType.RESET_PASSWORD);
        String link = appProperties.baseUrl() + "/password/reset?token=" + token;
        send(user, "mail.reset.subject", "mail.reset.body", link);
    }

    private void send(User user, String subjectKey, String bodyKey, String link) {
        Locale locale = Locale.forLanguageTag(user.getLocale());
        mailService.send(user.getEmail(), user.getName(),
                messages.getIn(locale, subjectKey),
                messages.getIn(locale, bodyKey, user.getName(), link));
    }
}
