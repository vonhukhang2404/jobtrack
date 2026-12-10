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
}
