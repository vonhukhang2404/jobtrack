package com.khang.jobtrack.ai;

import com.khang.jobtrack.common.LocalizedError;

/**
 * AI機能で発生したエラー（APIキー未設定、通信エラー、応答の形式不正、利用回数の上限など）。
 * メッセージは messages*.properties のキー（例: ai.error.parse）。画面では Messages で文章にする。
 */
public class AiException extends RuntimeException implements LocalizedError {

    private final transient Object[] args;

    public AiException(String code, Object... args) {
        super(code);
        this.args = args;
    }

    public AiException(String code, Throwable cause) {
        super(code, cause);
        this.args = new Object[0];
    }

    public AiException(String code, Throwable cause, Object... args) {
        super(code, cause);
        this.args = args;
    }

    @Override
    public String getCode() {
        return getMessage();
    }

    @Override
    public Object[] getArgs() {
        return args;
    }
}
