package com.khang.jobtrack.mail;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** 開発用：メールを送らず、内容をログに出す（BREVO_API_KEY が未設定のとき） */
public class LoggingMailService implements MailService {

    private static final Logger log = LoggerFactory.getLogger(LoggingMailService.class);

    @Override
    public void send(String to, String toName, String subject, String text) {
        log.info("\n===== [開発用] メール（送信していません）=====\nTo: {}\nSubject: {}\n\n{}\n=====", to, subject, text);
    }
}
