package com.khang.jobtrack.ai;

import java.util.List;

/**
 * 説明会・面接で「自分から聞く質問」（逆質問）の AI の結果。
 * @param questions 聞くとよい質問（理由つき）
 * @param avoid     聞かないほうがよい質問の例（理由つき）
 */
public record ReverseQuestions(List<Item> questions, List<String> avoid) {

    /** @param why その質問をするとよい理由（やさしい日本語） */
    public record Item(String question, String why) {
    }
}
