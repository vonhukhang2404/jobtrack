package com.khang.jobtrack.importer;

import com.khang.jobtrack.common.LocalizedError;

/** アップロードされたファイルを読めなかった（メッセージは messages*.properties のキー） */
public class DocumentReadException extends RuntimeException implements LocalizedError {

    public DocumentReadException(String code) {
        super(code);
    }

    public DocumentReadException(String code, Throwable cause) {
        super(code, cause);
    }

    @Override
    public String getCode() {
        return getMessage();
    }

    @Override
    public Object[] getArgs() {
        return new Object[0];
    }
}
