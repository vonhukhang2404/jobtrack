package com.khang.jobtrack.config;

import com.khang.jobtrack.security.LoginHandlers;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;

@Configuration
public class SecurityConfig {

    /**
     * Content-Security-Policy：読み込んでよい場所を決める（XSS で外部のスクリプトを読まれても実行させない）
     *  - スクリプト：自分のサーバーと Bootstrap の CDN だけ（ページの中に書いたスクリプトは不可）
     *  - スタイル：自分・CDN・Google Fonts（style="..." は Bootstrap の書き方で使うので許可）
     *  - frame-ancestors 'none'：ほかのサイトの iframe に入れさせない（クリックジャッキング対策）
     */
    private static final String CSP = String.join("; ",
            "default-src 'self'",
            "script-src 'self' https://cdn.jsdelivr.net",
            "style-src 'self' 'unsafe-inline' https://cdn.jsdelivr.net https://fonts.googleapis.com",
            "font-src 'self' https://cdn.jsdelivr.net https://fonts.gstatic.com",
            "img-src 'self' data:",
            "connect-src 'self'",
            "object-src 'none'",
            "base-uri 'self'",
            "form-action 'self'",
            "frame-ancestors 'none'");

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http, LoginHandlers loginHandlers) throws Exception {
        http
                .authorizeHttpRequests(auth -> auth
                        // ログインしなくても使える画面
                        .requestMatchers("/login", "/register", "/verify", "/verify/resend",
                                "/password/forgot", "/password/reset", "/email/confirm", "/guide",
                                "/css/**", "/js/**", "/favicon.svg", "/error",
                                "/manifest.webmanifest", "/sw.js", "/offline.html", "/icons/**").permitAll()
                        // Vercel Cron から呼ばれる（中で CRON_SECRET を確認する）
                        .requestMatchers("/internal/cron/**").permitAll()
                        .anyRequest().authenticated()                                   // còn lại: phải đăng nhập
                )
                .formLogin(form -> form
                        .loginPage("/login")              // dùng trang login của mình
                        .usernameParameter("email")       // tên ô nhập email trong form
                        .successHandler(loginHandlers)    // thành công → reset số lần sai → trang chủ
                        .failureHandler(loginHandlers)    // thất bại → đếm số lần sai / chưa xác nhận email / bị khoá
                        .permitAll()
                )
                .logout(logout -> logout
                        .logoutSuccessUrl("/login?logout")
                        .permitAll()
                )
                .headers(headers -> headers
                        .contentSecurityPolicy(csp -> csp.policyDirectives(CSP))
                        .referrerPolicy(ref -> ref.policy(
                                ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN))
                        .permissionsPolicyHeader(p -> p.policy("camera=(), microphone=(), geolocation=(), payment=()"))
                );
        return http.build();
    }
}
