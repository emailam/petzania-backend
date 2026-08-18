package com.example.fauna.user.model.dto;

import com.example.fauna.user.model.dto.password.ChangePasswordDTO;
import com.example.fauna.user.model.dto.password.ResetPasswordDTO;
import com.example.fauna.user.model.dto.user.RegisterUserDTO;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UserPasswordValidationTest {

    private final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    static Stream<String> validPasswords() {
        return Stream.of(
                "password",   // lowercase only, exactly 8
                "PASSWORD",   // uppercase only
                "12345678",   // numbers only
                "!!!!!!!!",   // symbols only
                "x".repeat(32) // maximum length
        );
    }

    static Stream<String> invalidPasswords() {
        return Stream.of(null, "", "        ", "x".repeat(7), "x".repeat(33));
    }

    @ParameterizedTest
    @MethodSource("validPasswords")
    void userPasswordFields_acceptSimplePasswordsWithinLengthBounds(String password) {
        assertValid(registerDto(password), "password");
        assertValid(resetDto(password), "password");
        assertValid(changeDto(password), "newPassword");
    }

    @ParameterizedTest
    @MethodSource("invalidPasswords")
    void userPasswordFields_rejectMissingBlankOrOutOfRangePasswords(String password) {
        assertInvalid(registerDto(password), "password");
        assertInvalid(resetDto(password), "password");
        assertInvalid(changeDto(password), "newPassword");
    }

    private void assertValid(Object dto, String property) {
        assertTrue(validator.validateProperty(dto, property).isEmpty());
    }

    private void assertInvalid(Object dto, String property) {
        assertFalse(validator.validateProperty(dto, property).isEmpty());
    }

    private RegisterUserDTO registerDto(String password) {
        RegisterUserDTO dto = new RegisterUserDTO();
        dto.setPassword(password);
        return dto;
    }

    private ResetPasswordDTO resetDto(String password) {
        ResetPasswordDTO dto = new ResetPasswordDTO();
        dto.setPassword(password);
        return dto;
    }

    private ChangePasswordDTO changeDto(String password) {
        ChangePasswordDTO dto = new ChangePasswordDTO();
        dto.setNewPassword(password);
        return dto;
    }
}
