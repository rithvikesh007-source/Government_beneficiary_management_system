package com.gsbms.dto.beneficiary;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Fields a beneficiary may change on their own profile. Identity, income,
 * category and status remain staff-controlled.
 */
public record UpdateOwnProfileRequest(
        @NotBlank(message = "Phone number is required.")
        @Pattern(regexp = "^[6-9][0-9]{9}$",
                message = "Enter a 10-digit Indian mobile number starting with 6-9.")
        String phone,

        @Email(message = "Enter a valid email address.")
        @Size(max = 120, message = "Email must be at most 120 characters.")
        String email,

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

        @Size(max = 80, message = "Occupation must be at most 80 characters.")
        String occupation
) {
}