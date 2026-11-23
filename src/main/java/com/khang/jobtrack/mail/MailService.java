package com.khang.jobtrack.mail;

/** メール送信。本番は Brevo、APIキーがないとき（開発）はログに出すだけ */
public interface MailService {
    void send(String to, String toName, String subject, String text);
}
