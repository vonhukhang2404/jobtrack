package com.khang.jobtrack.service;

import com.khang.jobtrack.entity.User;
import com.khang.jobtrack.repository.UserRepository;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.LocalDateTime;

@Service
public class LoginUserDetailsService implements UserDetailsService {

    private final UserRepository userRepository;
    private final Clock clock;

    public LoginUserDetailsService(UserRepository userRepository, Clock clock) {
        this.userRepository = userRepository;
        this.clock = clock;
    }

    @Override
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {

        // メールアドレスは小文字で保存しているので、入力も小文字にそろえる
        User user = userRepository.findByEmail(UserService.normalizeEmail(email))
                .orElseThrow(() -> new UsernameNotFoundException("User not found"));

        return org.springframework.security.core.userdetails.User
                 .withUsername(user.getEmail())
                 .password(user.getPasswordHash())
                 .disabled(!user.isEmailVerified())                     // メール未確認 → ログイン不可
                 .accountLocked(user.isLocked(LocalDateTime.now(clock))) // 何度も間違えた → しばらくログイン不可
                 .roles("USER")
                 .build();
    }
}
