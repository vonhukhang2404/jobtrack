package com.khang.jobtrack.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 入力から NUL 文字（\u0000）を取り除く。
 * PostgreSQL は文字列に NUL を保存できず「invalid byte sequence 0x00」で 500 エラーになるため、
 * ログイン（Spring Security）も含めて、すべての入力の入り口でまとめて消す。
 * 文字コードの設定（CharacterEncodingFilter）の後に動くようにしている。
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class NulCharFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        chain.doFilter(new Clean(request), response);
    }

    static String clean(String s) {
        return s == null || s.indexOf('\u0000') < 0 ? s : s.replace("\u0000", "");
    }

    private static final class Clean extends HttpServletRequestWrapper {
        Clean(HttpServletRequest request) {
            super(request);
        }

        @Override
        public String getParameter(String name) {
            return clean(super.getParameter(name));
        }

        @Override
        public String[] getParameterValues(String name) {
            String[] values = super.getParameterValues(name);
            if (values == null) {
                return null;
            }
            String[] copy = new String[values.length];
            for (int i = 0; i < values.length; i++) {
                copy[i] = clean(values[i]);
            }
            return copy;
        }

        @Override
        public Map<String, String[]> getParameterMap() {
            Map<String, String[]> copy = new LinkedHashMap<>();
            super.getParameterMap().forEach((k, v) -> copy.put(k, getParameterValues(k)));
            return copy;
        }
    }
}
