package com.khang.jobtrack.inbox;

import java.util.List;

/**
 * AI が作った返信メールの下書き
 *
 * @param subject 件名
 * @param body    本文
 * @param points  使った敬語の説明（表現と意味）
 */
public record ReplyDraft(String subject, String body, List<Point> points) {

    public record Point(String phrase, String meaning) {
    }
}
