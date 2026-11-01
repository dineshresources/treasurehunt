package com.treasurehunt.treasurehunt.controller;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/players")
public class PlayerController {

    private final AuthController auth;

    public PlayerController(AuthController auth) {
        this.auth = auth;
    }

    // POST /api/players - register a player
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> register(@Valid @RequestBody AuthController.SignupRequest req) {
        return auth.signup(req);
    }
}