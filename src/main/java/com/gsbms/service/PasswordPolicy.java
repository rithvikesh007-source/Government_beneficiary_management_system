package com.gsbms.service;

import com.gsbms.dto.common.ApiError.FieldErrorDetail;
import com.gsbms.exception.ApiException;
import java.util.ArrayList;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/**
 * Single source of truth for password strength. Every place that accepts a new
 * password (self-registration, admin reset, self-service change) calls this
 * component, so the rule cannot drift between screens.
 */
@Component
public class PasswordPolicy {

    public static final int MIN_LENGTH = 10;
    public static final int MAX_LENGTH = 72;

    /**
     * Validates a new password and throws a 400 with field-level errors on
     * failure. The field names let the same policy serve different forms.
     */
    public void validate(String username, String password, String confirmation,
                         String passwordField, String confirmationField) {
        List<FieldErrorDetail> errors = new ArrayList<>();

        if (password == null || password.isBlank()) {
            errors.add(new FieldErrorDetail(passwordField, "Password is required."));
            throw validationFailure(errors);
        }
        if (password.length() < MIN_LENGTH || password.length() > MAX_LENGTH) {
            errors.add(new FieldErrorDetail(passwordField,
                    "Password must be between " + MIN_LENGTH + " and " + MAX_LENGTH + " characters."));
        }
        if (!password.chars().anyMatch(Character::isUpperCase)) {
            errors.add(new FieldErrorDetail(passwordField, "Password must include an uppercase letter."));
        }
        if (!password.chars().anyMatch(Character::isLowerCase)) {
            errors.add(new FieldErrorDetail(passwordField, "Password must include a lowercase letter."));
        }
        if (!password.chars().anyMatch(Character::isDigit)) {
            errors.add(new FieldErrorDetail(passwordField, "Password must include a digit."));
        }
        if (!password.chars().anyMatch(ch -> !Character.isLetterOrDigit(ch))) {
            errors.add(new FieldErrorDetail(passwordField, "Password must include a special character."));
        }
        if (username != null && password.equalsIgnoreCase(username)) {
            errors.add(new FieldErrorDetail(passwordField, "Password must not be the same as the username."));
        }
        if (confirmation != null && !password.equals(confirmation)) {
            errors.add(new FieldErrorDetail(confirmationField, "Passwords do not match."));
        }

        if (!errors.isEmpty()) {
            throw validationFailure(errors);
        }
    }

    /** Human-readable rules used by the registration and change-password screens. */
    public List<String> requirements() {
        return List.of(
                "At least " + MIN_LENGTH + " characters",
                "At least one uppercase letter",
                "At least one lowercase letter",
                "At least one digit",
                "At least one special character",
                "Different from the username");
    }

    private static ApiException validationFailure(List<FieldErrorDetail> errors) {
        return new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED",
                "The password does not meet the required policy.", errors);
    }
}