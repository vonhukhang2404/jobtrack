package com.khang.jobtrack.ai;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Groq の呼び出し（手元の偽サーバーで確かめる。本物の API は使わない） */
class GroqClientTest {

    HttpServer server;
    final List<String> bodies = new CopyOnWriteArrayList<>();

    /** rejectEffort=true なら、reasoning_effort が入った依頼を 400 で断る偽サーバー */
    String start(boolean rejectEffort, int status) throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/chat/completions", ex -> {
            String body = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            bodies.add(body);
            int code = rejectEffort && body.contains("reasoning_effort") ? 400 : status;
            byte[] out = (code == 200
                    ? "{\"choices\":[{\"message\":{\"content\":\"{\\\"ok\\\":true}\"}}]}"
                    : "{\"error\":{\"message\":\"bad\"}}").getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "application/json");
            ex.sendResponseHeaders(code, out.length);
            ex.getResponseBody().write(out);
            ex.close();
        });
        server.start();
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @AfterEach
    void stop() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    @DisplayName("gpt-oss には reasoning_effort=low を付けて送る")
    void sendsEffort() throws IOException {
        GroqClient client = new GroqClient("key", "openai/gpt-oss-120b", start(false, 200), "low");
        assertThat(client.generateJson("JSON で")).isEqualTo("{\"ok\":true}");
        assertThat(bodies.get(0)).contains("\"reasoning_effort\":\"low\"").contains("\"json_object\"");
    }

    @Test
    @DisplayName("Groq が断ったら、付けずにもう一度。次からは付けない（AI が使えなくならない）")
    void fallsBackWhenRejected() throws IOException {
        GroqClient client = new GroqClient("key", "openai/gpt-oss-120b", start(true, 200), "low");
        assertThat(client.generateJson("1回目")).isEqualTo("{\"ok\":true}");
        assertThat(client.generateJson("2回目")).isEqualTo("{\"ok\":true}");
        assertThat(bodies).hasSize(3);   // 1回目：付けて断られる → 付けずに成功、2回目：最初から付けない
        assertThat(bodies.get(1)).doesNotContain("reasoning_effort");
        assertThat(bodies.get(2)).doesNotContain("reasoning_effort");
        assertThat(client.effortRejected()).isTrue();
    }

    @Test
    @DisplayName("gpt-oss 以外のモデル・設定が空なら送らない。ほかの 400 はそのままエラー")
    void otherModels() throws IOException {
        String url = start(false, 400);
        GroqClient llama = new GroqClient("key", "llama-3.3-70b-versatile", url, "low");
        assertThatThrownBy(() -> llama.generateJson("x")).isInstanceOf(AiException.class);
        assertThat(bodies).hasSize(1);
        assertThat(bodies.get(0)).doesNotContain("reasoning_effort");
    }

    /** limited に入っているモデルの依頼だけ 429（Retry-After: 30）を返す偽サーバー */
    String startLimited(java.util.Set<String> limited) throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/chat/completions", ex -> {
            String body = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            bodies.add(body);
            boolean hit = limited.stream().anyMatch(m -> body.contains("\"model\":\"" + m + "\""));
            byte[] out = (hit ? "{\"error\":{\"message\":\"rate limit\"}}"
                    : "{\"choices\":[{\"message\":{\"content\":\"{\\\"ok\\\":true}\"}}]}").getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "application/json");
            if (hit) {
                ex.getResponseHeaders().add("Retry-After", "30");
            }
            ex.sendResponseHeaders(hit ? 429 : 200, out.length);
            ex.getResponseBody().write(out);
            ex.close();
        });
        server.start();
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    @Test
    @DisplayName("メインのモデルが上限（429）なら予備のモデルでやり直す。上限のモデルはしばらく飛ばす")
    void fallsBackToNextModelOn429() throws IOException {
        var clock = new java.util.concurrent.atomic.AtomicReference<>(java.time.Instant.parse("2026-12-14T01:00:00Z"));
        java.time.Clock c = new java.time.Clock() {
            public java.time.ZoneId getZone() { return java.time.ZoneOffset.UTC; }
            public java.time.Clock withZone(java.time.ZoneId z) { return this; }
            public java.time.Instant instant() { return clock.get(); }
        };
        String url = startLimited(java.util.Set.of("openai/gpt-oss-120b"));
        GroqClient client = new GroqClient("key", "openai/gpt-oss-120b", url, "low", "openai/gpt-oss-20b, openai/gpt-oss-20b", c);
        assertThat(client.models()).containsExactly("openai/gpt-oss-120b", "openai/gpt-oss-20b");

        assertThat(client.generateJson("1回目")).isEqualTo("{\"ok\":true}");
        assertThat(bodies).hasSize(2);
        assertThat(bodies.get(1)).contains("openai/gpt-oss-20b").contains("reasoning_effort");

        // 30 秒（Retry-After）の間は、上限のモデルに送らない
        assertThat(client.generateJson("2回目")).isEqualTo("{\"ok\":true}");
        assertThat(bodies).hasSize(3);
        assertThat(bodies.get(2)).contains("openai/gpt-oss-20b");

        // 時間が過ぎたら、またメインから試す
        clock.set(clock.get().plusSeconds(31));
        client.generateJson("3回目");
        assertThat(bodies.get(3)).contains("openai/gpt-oss-120b");
    }

    @Test
    @DisplayName("全部のモデルが上限なら「上限に達しました」のエラー")
    void allModelsLimited() throws IOException {
        String url = startLimited(java.util.Set.of("openai/gpt-oss-120b", "openai/gpt-oss-20b"));
        GroqClient client = new GroqClient("key", "openai/gpt-oss-120b", url, "low", "openai/gpt-oss-20b", java.time.Clock.systemUTC());
        assertThatThrownBy(() -> client.generateJson("x"))
                .isInstanceOf(AiException.class).hasMessageContaining("rateLimit");
        assertThat(bodies).hasSize(2);
        // 両方とも休み中なので、次は Groq に送らずにすぐエラー
        assertThatThrownBy(() -> client.generateJson("y")).isInstanceOf(AiException.class);
        assertThat(bodies).hasSize(2);
    }
}
