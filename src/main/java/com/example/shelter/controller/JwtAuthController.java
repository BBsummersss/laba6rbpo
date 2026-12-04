package com.example.shelter.controller;

import com.example.shelter.model.User;
import com.example.shelter.service.SessionService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/auth")
public class JwtAuthController {
    private final SessionService sessions;

    public JwtAuthController(SessionService sessions) { this.sessions = sessions; }

    public record LoginRequest(String username, String password, String deviceId) {}
    public record RegisterRequest(String name, String email, String username,
                                  String password, String deviceId) {}
    public record RefreshRequest(String refreshToken) {}

    @PostMapping("/login")
    public SessionService.TokenPair login(@RequestBody LoginRequest request) {
        return sessions.login(request.username(), request.password(), request.deviceId());
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public SessionService.TokenPair register(@RequestBody RegisterRequest request) {
        User user = new User();
        user.setName(request.name());
        user.setEmail(request.email());
        user.setUsername(request.username());
        user.setPassword(request.password());
        return sessions.register(user, request.deviceId());
    }

    @PostMapping("/refresh")
    public SessionService.TokenPair refresh(@RequestBody RefreshRequest request) {
        return sessions.refresh(request.refreshToken());
    }
}
