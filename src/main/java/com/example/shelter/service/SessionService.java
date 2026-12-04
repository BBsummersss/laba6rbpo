package com.example.shelter.service;

import com.example.shelter.model.*;
import com.example.shelter.repository.*;
import com.example.shelter.security.JwtService;
import io.jsonwebtoken.Claims;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Locale;

@Service
public class SessionService {
    private final UserRepository users;
    private final UserSessionRepository sessions;
    private final UserService userService;
    private final PasswordEncoder encoder;
    private final JwtService jwt;

    public SessionService(UserRepository users, UserSessionRepository sessions,
                          UserService userService, PasswordEncoder encoder, JwtService jwt) {
        this.users = users;
        this.sessions = sessions;
        this.userService = userService;
        this.encoder = encoder;
        this.jwt = jwt;
    }

    public record TokenPair(String accessToken, String refreshToken) {}

    @Transactional
    public TokenPair login(String username, String password, String deviceId) {
        if (username == null || username.isBlank() || password == null || password.isBlank())
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Укажите логин и пароль");
        User user = users.findByUsername(username.toLowerCase(Locale.ROOT));
        if (user == null || user.getPassword() == null || !Boolean.TRUE.equals(user.getEnabled())
                || !encoder.matches(password, user.getPassword())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Неверный логин или пароль");
        }
        return issue(user.getUsername(), deviceId);
    }

    @Transactional
    public TokenPair register(User newUser, String deviceId) {
        User user = userService.register(newUser); // Все проверки из лабораторной №4 сохранены.
        return issue(user.getUsername(), deviceId);
    }

    private TokenPair issue(String username, String deviceId) {
        Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        String access = jwt.makeAccess(username, now);
        String refresh = jwt.makeRefresh(username, now);
        UserSession session = new UserSession();
        session.setUsername(username);
        session.setDeviceId(deviceId);
        session.setAccessToken(access);
        session.setRefreshToken(refresh);
        session.setAccessTokenExpiry(jwt.accessExpiry(now));
        session.setRefreshTokenExpiry(jwt.refreshExpiry(now));
        session.setStatus(SessionStatus.ACTIVE);
        sessions.saveAndFlush(session);
        return new TokenPair(access, refresh);
    }

    @Transactional(noRollbackFor = SessionReusedException.class)
    public TokenPair refresh(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank())
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Укажите refreshToken");

        Claims claims = jwt.verify(refreshToken, "refresh");
        UserSession old = sessions.findByRefreshTokenForUpdate(refreshToken)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Сессия не найдена"));

        // Повторный refresh переводит сессию из USED в REVOKED.
        if (old.getStatus() == SessionStatus.USED) {
            old.setStatus(SessionStatus.REVOKED);
            sessions.saveAndFlush(old);
            throw new SessionReusedException();
        }
        if (old.getStatus() != SessionStatus.ACTIVE
                || !old.getRefreshTokenExpiry().isAfter(Instant.now())
                || !old.getUsername().equals(claims.getSubject())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Сессия недействительна");
        }
        User user = users.findByUsername(old.getUsername());
        if (user == null || !Boolean.TRUE.equals(user.getEnabled()))
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Пользователь недоступен");

        old.setStatus(SessionStatus.USED);
        sessions.save(old);
        // Новая пара сохраняется в одной транзакции.
        return issue(old.getUsername(), old.getDeviceId());
    }
}
