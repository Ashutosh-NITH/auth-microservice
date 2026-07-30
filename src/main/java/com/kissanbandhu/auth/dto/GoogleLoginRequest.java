package com.kissanbandhu.auth.dto;

public class GoogleLoginRequest {

    private String idToken;

    public void setIdToken(String token){
        this.idToken = token;
    }
    public String getIdToken(){
        return idToken;
    }
}