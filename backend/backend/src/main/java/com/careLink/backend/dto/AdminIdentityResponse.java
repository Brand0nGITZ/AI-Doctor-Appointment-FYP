package com.careLink.backend.dto;

import com.careLink.backend.entity.AppUser;

public record AdminIdentityResponse(String name, String email, String role) {
    public static AdminIdentityResponse from(AppUser user) {
        return new AdminIdentityResponse(user.getFullName(), user.getEmail(), user.getRole());
    }
}
