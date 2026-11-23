package com.khang.jobtrack.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;
import org.springframework.stereotype.Component;

/**
 * パスワード変更・再設定・退会のときに、ほかの端末のログインを終わらせる
 * （盗まれたセッションが残らないように）。セッションは DB（spring_session）にある。
 */
@Component
public class SessionTerminator {

    private final FindByIndexNameSessionRepository<? extends Session> sessions;

    public SessionTerminator(FindByIndexNameSessionRepository<? extends Session> sessions) {
        this.sessions = sessions;
    }

    /** この会員のセッションを、今のもの（current）以外すべて消す */
    public void terminateOthers(String email, HttpServletRequest request) {
        HttpSession current = request == null ? null : request.getSession(false);
        String currentId = current == null ? null : current.getId();
        sessions.findByPrincipalName(email).keySet().stream()
                .filter(id -> !id.equals(currentId))
                .forEach(sessions::deleteById);
    }

    /** この会員のセッションをすべて消す */
    public void terminateAll(String email) {
        sessions.findByPrincipalName(email).keySet().forEach(sessions::deleteById);
    }
}
