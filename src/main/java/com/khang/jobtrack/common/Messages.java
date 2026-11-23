package com.khang.jobtrack.common;

import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Component;

/** messages*.properties から、今の画面の言語で文言を取り出す */
@Component
public class Messages {

    private final MessageSource messageSource;

    public Messages(MessageSource messageSource) {
        this.messageSource = messageSource;
    }

    public String get(String code, Object... args) {
        // キーが見つからないときはキーそのものを表示（画面が 500 にならないように）
        return messageSource.getMessage(code, args, code, LocaleContextHolder.getLocale());
    }

    /** 言語を指定して取り出す（メールなど、画面の外で使う） */
    public String getIn(java.util.Locale locale, String code, Object... args) {
        return messageSource.getMessage(code, args, code, locale);
    }

    /** 対応している言語（ja / en / vi）のどれか。それ以外は ja */
    public static String supportedLanguage(java.util.Locale locale) {
        String lang = locale == null ? "ja" : locale.getLanguage();
        return switch (lang) {
            case "en", "vi" -> lang;
            default -> "ja";
        };
    }

    public String get(LocalizedError error) {
        return get(error.getCode(), error.getArgs());
    }
}
