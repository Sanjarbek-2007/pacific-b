package com.pacific.auth;

import com.pacific.common.ApiException;
import com.pacific.profile.Profile;
import com.pacific.profile.ProfileRepository;
import com.pacific.user.User;
import com.pacific.user.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final UserRepository users;
    private final ProfileRepository profiles;
    private final PasswordEncoder encoder;
    private final JwtService jwt;

    public AuthService(UserRepository users, ProfileRepository profiles,
                       PasswordEncoder encoder, JwtService jwt) {
        this.users = users;
        this.profiles = profiles;
        this.encoder = encoder;
        this.jwt = jwt;
    }

    @Transactional
    public AuthDtos.AuthResponse register(AuthDtos.RegisterRequest req) {
        if (users.existsByEmail(req.email().toLowerCase())) {
            throw ApiException.conflict("Email already registered");
        }
        User u = new User();
        u.setEmail(req.email().toLowerCase());
        u.setPasswordHash(encoder.encode(req.password()));
        u.setLanguage(req.language() == null ? "en" : req.language());
        if (req.biometricHash() != null) {
            // Server stores a hash of the biometric template (not the raw template).
            u.setBiometricHash(encoder.encode(req.biometricHash()));
        }
        if (req.voicePhrase() != null) {
            u.setVoicePhrase(req.voicePhrase());
        }
        u = users.save(u);

        // Create empty profile shell
        Profile p = new Profile();
        p.setUserId(u.getId());
        profiles.save(p);

        String token = jwt.issue(u.getId(), u.getRole());
        return new AuthDtos.AuthResponse(token, u.getId().toString(), u.getEmail(), u.getRole());
    }

    public AuthDtos.AuthResponse login(AuthDtos.LoginRequest req) {
        User u = users.findByEmail(req.email().toLowerCase())
                .orElseThrow(() -> ApiException.unauthorized("Invalid credentials"));
        if (!encoder.matches(req.password(), u.getPasswordHash())) {
            throw ApiException.unauthorized("Invalid credentials");
        }
        String token = jwt.issue(u.getId(), u.getRole());
        return new AuthDtos.AuthResponse(token, u.getId().toString(), u.getEmail(), u.getRole());
    }

    public AuthDtos.AuthResponse biometricLogin(AuthDtos.BiometricLoginRequest req) {
        User u = users.findByEmail(req.email().toLowerCase())
                .orElseThrow(() -> ApiException.unauthorized("Invalid credentials"));
        if (u.getBiometricHash() == null
                || !encoder.matches(req.biometricHash(), u.getBiometricHash())) {
            throw ApiException.unauthorized("Biometric mismatch");
        }
        if (u.getVoicePhrase() != null && req.voicePhrase() != null
                && !u.getVoicePhrase().equalsIgnoreCase(req.voicePhrase().trim())) {
            throw ApiException.unauthorized("Voice phrase mismatch");
        }
        String token = jwt.issue(u.getId(), u.getRole());
        return new AuthDtos.AuthResponse(token, u.getId().toString(), u.getEmail(), u.getRole());
    }
}
