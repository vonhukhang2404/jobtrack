package com.khang.jobtrack.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/** アプリ全体の設定（環境変数から） */
@Component
public class AppProperties {

    private final String baseUrl;
    private final String demoEmail;

    public AppProperties(@Value("${app.base-url:}") String baseUrl,
                         @Value("${app.demo-email:demo@jobtrack.local}") String demoEmail) {
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.demoEmail = demoEmail;
    }

    /**
     * メールのリンクに使う URL。APP_BASE_URL があればそれ、なければ今のリクエストから作る
     * （画面の操作中なら Vercel のドメインが自動で入る。cron のようにリクエストがない場合は空）
     */
    public String baseUrl() {
        if (!baseUrl.isBlank()) {
            return baseUrl;
        }
        try {
            return ServletUriComponentsBuilder.fromCurrentContextPath().build().toUriString();
        } catch (IllegalStateException noRequest) {
            return "";
        }
    }

    public boolean isDemo(String email) {
        return email != null && email.equalsIgnoreCase(demoEmail);
    }

    public String getDemoEmail() {
        return demoEmail;
    }
}
