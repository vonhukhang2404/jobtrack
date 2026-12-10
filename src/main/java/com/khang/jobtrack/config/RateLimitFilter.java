package com.khang.jobtrack.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 同じ IP から短い時間に何度も送られたら止める（429 Too Many Requests）。
 *
 *  - ログイン：5 分に 40 回まで（アカウントごとのロックとは別。たくさんのアカウントを順に試す攻撃への対策。
 *    展示会では同じ Wi-Fi から何人もお試し用アカウントでログインするので、少し多めにしている）
 *  - 会員登録・パスワード再設定・確認メールの再送：15 分に 10 回まで（メールを大量に送らせない。送信数の無料枠を守る）
 *
 * 数えるのは POST だけ。記録はメモリ（サーバーが再起動したら消える。それでよい）。
 * IP は Vercel が付ける X-Forwarded-For から（server.forward-headers-strategy=framework で getRemoteAddr に入る）。
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)   // 転送ヘッダーの処理（最優先）のあと、Spring Security より前
public class RateLimitFilter extends OncePerRequestFilter {

    /** ルール：何回まで・どのくらいの時間で */
    public record Rule(String name, int max, Duration window) {
    }

    static final Rule LOGIN = new Rule("login", 40, Duration.ofMinutes(5));
    static final Rule MAIL = new Rule("mail", 10, Duration.ofMinutes(15));
    /** 覚えておく IP の数の上限（攻撃でメモリがいっぱいにならないように） */
    static final int MAX_KEYS = 20_000;

    private final Map<String, Deque<Long>> hits = new ConcurrentHashMap<>();
    private final Clock clock;

    public RateLimitFilter(Clock clock) {
        this.clock = clock;
    }

    static Rule ruleFor(String method, String path) {
        if (!"POST".equals(method)) {
            return null;
        }
        return switch (path) {
            case "/login" -> LOGIN;
            case "/register", "/password/forgot", "/verify/resend" -> MAIL;
            default -> null;
        };
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Rule rule = ruleFor(request.getMethod(), request.getRequestURI().substring(request.getContextPath().length()));
        if (rule != null && !allow(rule, request.getRemoteAddr())) {
            response.setHeader("Retry-After", String.valueOf(rule.window().toSeconds()));
            response.sendError(429);
            return;
        }
        chain.doFilter(request, response);
    }

    /** この IP は、まだ送ってよいか（よければ 1 回数える） */
    boolean allow(Rule rule, String ip) {
        long now = clock.millis();
        long from = now - rule.window().toMillis();
        if (hits.size() > MAX_KEYS) {
            // 古い記録を捨てる（それでも多ければ全部捨てる）
            hits.entrySet().removeIf(e -> { synchronized (e.getValue()) { return e.getValue().isEmpty() || e.getValue().peekLast() < from; } });
            if (hits.size() > MAX_KEYS) {
                hits.clear();
            }
        }
        Deque<Long> times = hits.computeIfAbsent(rule.name() + "|" + ip, k -> new ArrayDeque<>());
        synchronized (times) {
            while (!times.isEmpty() && times.peekFirst() <= from) {
                times.pollFirst();
            }
            if (times.size() >= rule.max()) {
                return false;
            }
            times.addLast(now);
            return true;
        }
    }
}
