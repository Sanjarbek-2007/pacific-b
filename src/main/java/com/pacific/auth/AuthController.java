package com.pacific.auth;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService service;

    public AuthController(AuthService service) { this.service = service; }

    @PostMapping("/register")
    public AuthDtos.AuthResponse register(@Valid @RequestBody AuthDtos.RegisterRequest req) {
        return service.register(req);
    }

    @PostMapping("/login")
    public AuthDtos.AuthResponse login(@Valid @RequestBody AuthDtos.LoginRequest req) {
        return service.login(req);
    }

    @PostMapping("/login/biometric")
    public AuthDtos.AuthResponse biometric(@Valid @RequestBody AuthDtos.BiometricLoginRequest req) {
        return service.biometricLogin(req);
    }
}
