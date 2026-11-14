package com.gsbms.dto.user;

/** Created account plus the one-time generated password, when applicable. */
public record UserCreationResponse(
        UserDetailResponse user,
        String temporaryPassword
) {
}