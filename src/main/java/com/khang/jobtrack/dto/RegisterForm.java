package com.khang.jobtrack.dto;

import com.khang.jobtrack.validation.InputLimits;
import com.khang.jobtrack.validation.MaxBytes;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public class RegisterForm {

    @NotBlank(message = "{valid.name.required}")
    @Size(max = 50, message = "{valid.name.max50}")
    private String name;

    @NotBlank(message = "{valid.email.required}")
    @Email(message = "{valid.email.format}")
    @Size(max = 254, message = "{valid.email.format}")
    private String email;

    @NotNull(message = "{valid.password.size}") // 空欄は @Size(min = 8) だけでエラーにする（同じ文言が 2 回出ないように）
    @Size(min = 8, max = 72, message = "{valid.password.size}")
    @MaxBytes(InputLimits.PASSWORD_BYTES)
    private String password;

    /** 確認用にもう一度入力したパスワード（打ち間違いでログインできなくなるのを防ぐ） */
    private String confirmPassword;

    public boolean confirmMatches() {
        return password != null && password.equals(confirmPassword);
    }

    public String getConfirmPassword() {
        return confirmPassword;
    }

    public void setConfirmPassword(String confirmPassword) {
        this.confirmPassword = confirmPassword;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }
}