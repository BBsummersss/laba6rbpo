package com.example.shelter.service;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
public class SessionReusedException extends ResponseStatusException {
    public SessionReusedException() {
        super(HttpStatus.UNAUTHORIZED, "Refresh-токен уже использован");
    }
}
