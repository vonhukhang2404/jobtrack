package com.khang.jobtrack.common;

/**
 * 画面に表示するエラー。メッセージは直接の文章ではなく messages*.properties のキー（code）と引数で持つ。
 * → 画面の言語（日本語 / English / Tiếng Việt）に合わせて Messages が文章にする。
 */
public interface LocalizedError {
    String getCode();

    Object[] getArgs();
}
