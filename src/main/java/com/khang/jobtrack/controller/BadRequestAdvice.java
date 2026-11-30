package com.khang.jobtrack.controller;

import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.beans.InvalidPropertyException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;

/**
 * 画面からは送れない、おかしな形のリクエストを 500 ではなく 400 にする。
 * 例：items[999999].title のような大きすぎる番号（一覧の自動拡張の上限を超える）。
 */
@ControllerAdvice
public class BadRequestAdvice {

    @ExceptionHandler(InvalidPropertyException.class)
    public void badProperty(HttpServletResponse response) throws IOException {
        response.sendError(HttpStatus.BAD_REQUEST.value());
    }
}
