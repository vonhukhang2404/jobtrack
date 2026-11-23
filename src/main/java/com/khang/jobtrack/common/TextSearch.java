package com.khang.jobtrack.common;

import java.util.Locale;

/** 一覧の検索：キーワードがどれかの項目に含まれるか（大文字小文字は区別しない） */
public final class TextSearch {

    private TextSearch() {
    }

    public static boolean matches(String keyword, String... fields) {
        if (keyword == null || keyword.isBlank()) {
            return true;
        }
        String k = keyword.trim().toLowerCase(Locale.ROOT);
        for (String field : fields) {
            if (field != null && field.toLowerCase(Locale.ROOT).contains(k)) {
                return true;
            }
        }
        return false;
    }
}
