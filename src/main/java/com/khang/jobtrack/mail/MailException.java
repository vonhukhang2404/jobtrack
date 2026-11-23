package com.khang.jobtrack.mail;

/** メールを送れなかった */
public class MailException extends RuntimeException {
    public MailException(Throwable cause) {
        super(cause);
    }
}
