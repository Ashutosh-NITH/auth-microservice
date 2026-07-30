package com.kissanbandhu.auth.controllers;

import com.kissanbandhu.auth.dto.AuthResponse;
import com.kissanbandhu.auth.dto.GoogleLoginRequest;
import com.kissanbandhu.auth.dto.RefreshRequest;
import com.kissanbandhu.auth.dto.UserInfo;
import com.kissanbandhu.auth.entity.User;
import com.kissanbandhu.auth.repository.UserRepository;
import com.kissanbandhu.auth.services.AuthService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/auth")
public class AuthController {

    private final AuthService authService;
    private final UserRepository userRepository;

    public AuthController(AuthService authService, UserRepository userRepository) {
        this.authService = authService;
        this.userRepository = userRepository;
    }

    @PostMapping("/google")
    public ResponseEntity<?> googlelogin(@RequestBody GoogleLoginRequest googleLoginRequest) {
        try {
            AuthResponse response = authService.loginWithGoogle(googleLoginRequest.getIdToken());
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseEntity.status(401).body("Invalid google token id : " + e.getMessage());
        }
    }

    @PostMapping("/refresh")
    public ResponseEntity<?> refresh(@RequestBody RefreshRequest refreshRequest) {
        try {
            AuthResponse response = authService.refreshToken(refreshRequest.getRefreshToken());
            return ResponseEntity.ok(response);
        } catch (Exception e) {
            return ResponseEntity.status(401).body("Invalid refresh token : " + e.getMessage());
        }
    }

    @PostMapping("/logout")
    public ResponseEntity<?> logout(@RequestBody RefreshRequest refreshRequest) {
        try {
            authService.logout(refreshRequest.getRefreshToken());
            return ResponseEntity.ok("Logged out successfully");
        } catch (Exception e) {
            return ResponseEntity.status(400).body("Logout failed : " + e.getMessage());
        }
    }

    @GetMapping("/me")
    public ResponseEntity<?> getCurrentUser(Authentication authentication) {
        String email = authentication.getName();

        User user = userRepository.findByEmail(email).orElse(null);

        if (user == null) {
            return ResponseEntity.status(404).body("User not found");
        }

        return ResponseEntity.ok(new UserInfo(user));
    }
}