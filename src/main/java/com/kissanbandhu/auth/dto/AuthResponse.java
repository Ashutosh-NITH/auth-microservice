package com.kissanbandhu.auth.dto;


public class AuthResponse {
    private final String accessToken;
    private final String refreshToken;
    private final UserInfo user;

    public AuthResponse(String accessToken , String refreshToken, UserInfo user){
        this.accessToken = accessToken;
        this.refreshToken = refreshToken;
        this.user = user;
    }

    public String getAccessToken() {
        return this.accessToken;
    }
    public String getRefreshToken() {return this.refreshToken; }
    public UserInfo getUser() {
        return this.user;
    }

}
