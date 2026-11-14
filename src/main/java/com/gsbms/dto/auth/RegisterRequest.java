package com.gsbms.dto.auth;

import com.gsbms.domain.enums.BeneficiaryCategory;
import com.gsbms.domain.enums.Gender;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Public beneficiary self-registration. The login identity and the citizen
 * record are created together in one transaction.
 */
public record RegisterRequest(
        @NotBlank(message = "Username is required.")
        @Pattern(regexp = "^[a-zA-Z0-9._-]{4,50}$",
                message = "Username must be 4-50 characters using letters, digits, dot, underscore or hyphen.")
        String username,

        @NotBlank(message = "Email is required.")
        @Email(message = "Enter a valid email address.")
        @Size(max = 120, message = "Email must be at most 120 characters.")
        String email,

        @NotBlank(message = "Password is required.")
        @Size(min = 10, max = 72, message = "Password must be between 10 and 72 characters.")
        String password,

        @NotBlank(message = "Please confirm the password.")
        String confirmPassword,

        @NotBlank(message = "Full name is required.")
        @Size(max = 120, message = "Full name must be at most 120 characters.")
        String fullName,

        @NotNull(message = "Date of birth is required.")
        @Past(message = "Date of birth must be in the past.")
        LocalDate dateOfBirth,

        @NotNull(message = "Gender is required.")
        Gender gender,

        @NotBlank(message = "Phone number is required.")
        @Pattern(regexp = "^[6-9][0-9]{9}$",
                message = "Enter a 10-digit Indian mobile number starting with 6-9.")
        String phone,

        @NotBlank(message = "Address is required.")
        @Size(max = 255, message = "Address must be at most 255 characters.")
        String addressLine,

        @NotBlank(message = "District is required.")
        @Size(max = 80, message = "District must be at most 80 characters.")
        String district,

        @NotBlank(message = "State is required.")
        @Size(max = 80, message = "State must be at most 80 characters.")
        String state,

        @NotBlank(message = "PIN code is required.")
        @Pattern(regexp = "^[1-9][0-9]{5}$", message = "Enter a valid 6-digit PIN code.")
        String pincode,

        @NotNull(message = "Annual income is required.")
        @DecimalMin(value = "0.0", message = "Annual income cannot be negative.")
        @Digits(integer = 12, fraction = 2, message = "Annual income may have at most 2 decimals.")
        BigDecimal annualIncome,

        @NotNull(message = "Category is required.")
        BeneficiaryCategory category,

        @Size(max = 80, message = "Occupation must be at most 80 characters.")
        String occupation
) {
}