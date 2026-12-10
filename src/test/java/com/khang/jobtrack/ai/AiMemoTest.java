package com.khang.jobtrack.ai;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/** AI の結果をメモリに覚える部品 */
class AiMemoTest {

    @Test
    @DisplayName("最近使った300件だけ覚える（古いものから消える）")
    void bounded() {
        AiMemo memo = new AiMemo();
        int[] calls = {0};
        for (int i = 0; i < AiMemo.MAX + 50; i++) {
            String p = "p" + i;
            memo.get(p, () -> { calls[0]++; return p; }, s -> s);
        }
        assertThat(memo.size()).isEqualTo(AiMemo.MAX);
        memo.get("p0", () -> { calls[0]++; return "p0"; }, s -> s);   // 消えていたので呼ぶ
        memo.get("p349", () -> { calls[0]++; return "x"; }, s -> s);  // 覚えているので呼ばない
        assertThat(calls[0]).isEqualTo(AiMemo.MAX + 51);
    }
}
