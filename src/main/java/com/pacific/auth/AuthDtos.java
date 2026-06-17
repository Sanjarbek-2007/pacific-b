package com.pacific.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class AuthDtos {

    public record RegisterRequest(
            @Email @NotBlank String email,
            @NotBlank @Size(min = 8) String password,
            String language,
            String biometricHash,   // optional, from client-side biometric extraction
            String voicePhrase      // optional, phrase the user read on signup
    ) {}

    public record LoginRequest(
            @Email @NotBlank String email,
            @NotBlank String password
    ) {}

    public record BiometricLoginRequest(
            @Email @NotBlank String email,
            @NotBlank String biometricHash,
            String voicePhrase
    ) {}

    public record AuthResponse(
            String token,
            String userId,
            String email,
            String role
    ) {}
}
