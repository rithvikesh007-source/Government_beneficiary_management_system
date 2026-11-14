package com.gsbms.dto.user;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Editable profile fields. Usernames are immutable after creation. */
public record UpdateUserRequest(
        @NotBlank(message = "Full name is required.")
        @Size(max = 120, message = "Full name must be at most 120 characters.")
        String fullName,

        @NotBlank(message = "Email is required.")
        @Email(message = "Enter a valid email address.")
        @Size(max = 120, message = "Email must be at most 120 characters.")
        String email,

        @Pattern(regexp = "^$|^[6-9][0-9]{9}$",
                message = "Enter a 10-digit Indian mobile number starting with 6-9.")
        String phone
) {
}