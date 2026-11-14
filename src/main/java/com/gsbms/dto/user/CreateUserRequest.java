package com.gsbms.dto.user;

import com.gsbms.domain.enums.RoleCode;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Set;

/**
 * Creates a staff account. Beneficiary logins are created through public
 * registration, never through this endpoint.
 */
public record CreateUserRequest(
        @NotBlank(message = "Username is required.")
        @Pattern(regexp = "^[a-zA-Z0-9._-]{4,50}$",
                message = "Username must be 4-50 characters using letters, digits, dot, underscore or hyphen.")
        String username,

        @NotBlank(message = "Email is required.")
        @Email(message = "Enter a valid email address.")
        @Size(max = 120, message = "Email must be at most 120 characters.")
        String email,

        @NotBlank(message = "Full name is required.")
        @Size(max = 120, message = "Full name must be at most 120 characters.")
        String fullName,

        @Pattern(regexp = "^$|^[6-9][0-9]{9}$",
                message = "Enter a 10-digit Indian mobile number starting with 6-9.")
        String phone,

        @NotEmpty(message = "Select at least one role.")
        Set<RoleCode> roles,

        /**
         * Optional initial password. When omitted the server generates a strong
         * temporary password and returns it once.
         */
        @Size(max = 72, message = "Password must be at most 72 characters.")
        String password
) {
}