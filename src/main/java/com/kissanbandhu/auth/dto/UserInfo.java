package com.kissanbandhu.auth.dto;


import com.kissanbandhu.auth.entity.User;

public class UserInfo {
    private final Long userId;
    private final String name;
    private final String email;
    private final String role;

    public UserInfo(Long userId, String name, String email, String role) {
        this.userId = userId;
        this.name = name;
        this.email = email;
        this.role = role;
    }
    public UserInfo(User user) {
        userId = user.getId();
        this.name = user.getName();
        this.email = user.getEmail();
        this.role = user.getRole();
    }

    public Long getUser_id() {
        return userId;
    }

    public String getEmail() {
        return email;
    }

    public String getName() {
        return name;
    }

    public String getRole() {
        return role;
    }
}
