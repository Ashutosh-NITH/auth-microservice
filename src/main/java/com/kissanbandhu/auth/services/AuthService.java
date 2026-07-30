package com.kissanbandhu.auth.services;

import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.client.json.gson.GsonFactory;
import com.kissanbandhu.auth.dto.AuthResponse;
import com.kissanbandhu.auth.dto.UserInfo;
import com.kissanbandhu.auth.entity.RefreshToken;
import com.kissanbandhu.auth.entity.User;
import com.kissanbandhu.auth.repository.RefreshTokenRepository;
import com.kissanbandhu.auth.repository.UserRepository;
import com.kissanbandhu.auth.security.JwtUtil;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Collections;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final JwtUtil jwtUtil;

    @Value("${google.client.id}")
    private String googleClientId;

    public AuthService(UserRepository userRepository,
                       RefreshTokenRepository refreshTokenRepository,
                       JwtUtil jwtUtil) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.jwtUtil = jwtUtil;
    }


    public AuthResponse loginWithGoogle(String idTokenString) throws Exception {
        GoogleIdToken.Payload payload = verifyGoogleToken(idTokenString);

        String email = payload.getEmail();
        String name = (String) payload.get("name");

        User user = userRepository.findByEmail(email)
                .orElseGet(() -> userRepository.save(new User(name, email)));

        String accessToken = jwtUtil.generateAccessToken(user);
        String refreshToken = createAndSaveRefreshToken(user);

        return new AuthResponse(accessToken, refreshToken, new UserInfo(user));
    }

    private GoogleIdToken.Payload verifyGoogleToken(String idTokenString) throws Exception {
        GoogleIdTokenVerifier verifier = new GoogleIdTokenVerifier
                .Builder(new NetHttpTransport(), new GsonFactory())
                .setAudience(Collections.singleton(googleClientId))
                .build();

        GoogleIdToken idToken = verifier.verify(idTokenString);

        if (idToken == null) {
            throw new IllegalArgumentException("Invalid Google Token");
        }

        return idToken.getPayload();
    }

    public AuthResponse refreshToken(String refreshTokenStr) {
        RefreshToken storedToken = refreshTokenRepository.findByToken(refreshTokenStr)
                .orElseThrow(() -> new IllegalArgumentException("Invalid refresh token"));

        if (storedToken.isRevoked()) {
            throw new IllegalArgumentException("Refresh token has been revoked");
        }

        if (storedToken.getExpiryDate().isBefore(Instant.now())) {
            throw new IllegalArgumentException("Refresh token has expired");
        }

        User user = storedToken.getUserInfo();

        storedToken.setRevoked(true);
        refreshTokenRepository.save(storedToken);

        String accessToken = jwtUtil.generateAccessToken(user);
        String newRefreshToken = createAndSaveRefreshToken(user);

        return new AuthResponse(accessToken, newRefreshToken, new UserInfo(user));
    }

    public void logout(String refreshTokenStr) {
        RefreshToken storedToken = refreshTokenRepository.findByToken(refreshTokenStr)
                .orElseThrow(() -> new IllegalArgumentException("Invalid refresh token"));

        storedToken.setRevoked(true);
        refreshTokenRepository.save(storedToken);
    }


    private String createAndSaveRefreshToken(User user) {
        String token = jwtUtil.generateRefreshToken();

        RefreshToken refreshToken = new RefreshToken(
                token,
                Instant.now().plusSeconds(30L * 24 * 60 * 60),
                user
        );

        refreshTokenRepository.save(refreshToken);
        return token;
    }
}