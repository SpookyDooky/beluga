package com.beluga.properties.api.security.validation.validator;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EmptySource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.*;

class ApiSecurityKeyValidatorTest {

    private final ApiSecurityKeyValidator validator = new ApiSecurityKeyValidator();

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {
            "abc",
            "aaaaaa",
            "12345"
    })
    void shouldBeValid(final String securityKey) {
        assertTrue(validator.isValid(securityKey, null));
    }

    @ParameterizedTest
    @EmptySource
    @ValueSource(strings = {
            "    ",
            "\t\n"
    })
    void shouldBeInvalid(final String securityKey) {
        assertFalse(validator.isValid(securityKey, null));
    }
}