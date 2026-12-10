package com.khang.jobtrack.inbox;

import java.util.List;

/**
 * 敬語チェックの結果
 *
 * @param corrected 直した文章
 * @param comment   全体のひとこと
 * @param changes   直したところ（前・後・理由）
 */
public record KeigoCheck(String corrected, String comment, List<Change> changes) {

    public record Change(String before, String after, String why) {
    }
}
