package com.khang.jobtrack.common;

import java.util.List;

/**
 * CSV を作る（RFC 4180）。
 *  - 先頭に BOM を付ける → Excel で開いても日本語・ベトナム語が文字化けしない
 *  - , " 改行 を含む値は "..." で囲み、" は "" にする
 *  - = + - @ で始まる値の前に ' を付ける（Excel で数式として実行されないように：CSV インジェクション対策）
 */
public final class CsvWriter {

    private final StringBuilder sb = new StringBuilder("﻿");

    public CsvWriter row(List<String> values) {
        for (int i = 0; i < values.size(); i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(escape(values.get(i)));
        }
        sb.append("\r\n");
        return this;
    }

    public CsvWriter row(String... values) {
        return row(java.util.Arrays.asList(values));
    }

    static String escape(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        String v = value;
        char first = v.charAt(0);
        if (first == '=' || first == '+' || first == '-' || first == '@' || first == '\t' || first == '\r') {
            v = "'" + v;
        }
        if (v.contains(",") || v.contains("\"") || v.contains("\n") || v.contains("\r")) {
            return '"' + v.replace("\"", "\"\"") + '"';
        }
        return v;
    }

    @Override
    public String toString() {
        return sb.toString();
    }
}
