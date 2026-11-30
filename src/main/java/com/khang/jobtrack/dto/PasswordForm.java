package com.khang.jobtrack.dto;

import com.khang.jobtrack.validation.InputLimits;
import com.khang.jobtrack.validation.MaxBytes;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** 新しいパスワード（パスワード再設定・設定画面の変更で共通） */
public class PasswordForm {

    /** 設定画面での変更のときだけ使う（今のパスワード） */
    private String currentPassword;

    @NotNull(message = "{valid.password.size}") // 空欄は @Size(min = 8) だけでエラーにする（同じ文言が 2 回出ないように）
    @Size(min = 8, max = 72, message = "{valid.password.size}")
    @MaxBytes(InputLimits.PASSWORD_BYTES)
    private String newPassword;

    private String confirmPassword;

    /** パスワード再設定のときだけ使う（メールのリンクのトークン） */
    private String token;

    public boolean confirmMatches() {
        return newPassword != null && newPassword.equals(confirmPassword);
    }

    public String getCurrentPassword() { return currentPassword; }
    public void setCurrentPassword(String currentPassword) { this.currentPassword = currentPassword; }
    public String getNewPassword() { return newPassword; }
    public void setNewPassword(String newPassword) { this.newPassword = newPassword; }
    public String getConfirmPassword() { return confirmPassword; }
    public void setConfirmPassword(String confirmPassword) { this.confirmPassword = confirmPassword; }
    public String getToken() { return token; }
    public void setToken(String token) { this.token = token; }
}
