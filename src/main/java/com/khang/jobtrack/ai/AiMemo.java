package com.khang.jobtrack.ai;

import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * 応募に結びつかない AI（メールを読む・返信・敬語チェック）の結果を、メモリに少しだけ覚えておく。
 * 同じ指示文なら AI を呼ばず、1 日の回数も使わない
 * （展示会で、たくさんの人が同じ「例のメール」を試しても、回数がなくならないように）。
 *
 * - キーは指示文の SHA-256（本文をそのまま持たない）。指示文には今日の日付・画面の言語も入るので、日が変われば作り直す
 * - 最近使った 300 件だけ（古いものから消す）。サーバーが再起動したら消える（それでよい）
 * - 読めた結果だけ覚える（壊れた答えは覚えない）
 */
@Component
public class AiMemo {

    static final int MAX = 300;

    private final Map<String, String> map = new LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, String> eldest) {
            return size() > MAX;
        }
    };

    /**
     * @param prompt   AI への指示文
     * @param call     覚えていないときに AI を呼ぶ（回数を使うのはここだけ）
     * @param parse    AI の答えを読む（読めなければ例外 → 覚えない）
     */
    public <T> T get(String prompt, Supplier<String> call, Function<String, T> parse) {
        String key = sha256(prompt);
        String cached;
        synchronized (map) {
            cached = map.get(key);
        }
        if (cached != null) {
            return parse.apply(cached);
        }
        String json = call.get();
        T result = parse.apply(json);
        synchronized (map) {
            map.put(key, json);
        }
        return result;
    }

    int size() {
        synchronized (map) {
            return map.size();
        }
    }

    static String sha256(String s) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
