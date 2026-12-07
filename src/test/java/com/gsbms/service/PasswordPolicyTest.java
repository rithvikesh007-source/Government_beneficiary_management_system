package com.gsbms.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.gsbms.exception.ApiException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

/**
 * Unit tests for the single password policy used by registration, admin reset
 * and self-service password change.
 */
class PasswordPolicyTest {

    private final PasswordPolicy policy = new PasswordPolicy();

    @Test
    @DisplayName("A password meeting every rule is accepted")
    void acceptsCompliantPassword() {
        assertThatCode(() -> policy.validate("phase11.user", "Str0ng!Passw0rd",
                "Str0ng!Passw0rd", "password", "confirmPassword"))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("A blank password fails immediately with a required-field error")
    void rejectsBlankPassword() {
        assertThatThrownBy(() -> policy.validate("user", "   ", "   ", "password", "confirmPassword"))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getCode()).isEqualTo("VALIDATION_FAILED");
                    assertThat(ex.getFieldErrors())
                            .extracting(error -> error.field())
                            .containsExactly("password");
                    assertThat(ex.getFieldErrors().get(0).message()).isEqualTo("Password is required.");
                });
    }

    @Test
    @DisplayName("The policy reports every missing character class at once")
    void reportsAllMissingCharacterClasses() {
        assertThatThrownBy(() -> policy.validate("user", "aaaaaaaaaa",
                "aaaaaaaaaa", "newPassword", "confirmPassword"))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getFieldErrors())
                            .extracting(error -> error.field())
                            .containsOnly("newPassword");
                    assertThat(ex.getFieldErrors())
                            .extracting(error -> error.message())
                            .contains(
                                    "Password must include an uppercase letter.",
                                    "Password must include a digit.",
                                    "Password must include a special character.")
                            .doesNotContain("Password must include a lowercase letter.");
                });
    }

    @Test
    @DisplayName("Length boundaries are enforced inclusively")
    void enforcesLengthBoundaries() {
        String tenCharacters = "Abcdef1!xy";
        assertThat(tenCharacters).hasSize(PasswordPolicy.MIN_LENGTH);
        assertThatCode(() -> policy.validate("user", tenCharacters, tenCharacters,
                "password", "confirmPassword"))
                .doesNotThrowAnyException();

        String tooShort = "Abc1!xy";
        assertThatThrownBy(() -> policy.validate("user", tooShort, tooShort,
                "password", "confirmPassword"))
                .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getFieldErrors())
                        .extracting(error -> error.message())
                        .contains("Password must be between 10 and 72 characters."));

        String base = "Aa1!" + "x".repeat(PasswordPolicy.MAX_LENGTH);
        assertThat(base).hasSize(PasswordPolicy.MAX_LENGTH + 4);
        assertThatThrownBy(() -> policy.validate("user", base, base,
                "password", "confirmPassword"))
                .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getFieldErrors())
                        .extracting(error -> error.message())
                        .contains("Password must be between 10 and 72 characters."));
    }

    @Test
    @DisplayName("A password equal to the username is rejected case-insensitively")
    void rejectsUsernameAsPassword() {
        assertThatThrownBy(() -> policy.validate("Phase11.User", "phase11.user",
                "phase11.user", "password", "confirmPassword"))
                .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getFieldErrors())
                        .extracting(error -> error.message())
                        .contains("Password must not be the same as the username."));
    }

    @Test
    @DisplayName("A mismatched confirmation is reported against the confirmation field")
    void rejectsMismatchedConfirmation() {
        assertThatThrownBy(() -> policy.validate("user", "Str0ng!Passw0rd",
                "Str0ng!Passw0rd2", "password", "confirmPassword"))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getFieldErrors()).hasSize(1);
                    assertThat(ex.getFieldErrors().get(0).field()).isEqualTo("confirmPassword");
                    assertThat(ex.getFieldErrors().get(0).message()).isEqualTo("Passwords do not match.");
                });
    }

    @Test
    @DisplayName("Requirements text mirrors the enforced constants")
    void exposesHumanReadableRequirements() {
        assertThat(policy.requirements())
                .containsExactly(
                        "At least 10 characters",
                        "At least one uppercase letter",
                        "At least one lowercase letter",
                        "At least one digit",
                        "At least one special character",
                        "Different from the username");
    }
}
