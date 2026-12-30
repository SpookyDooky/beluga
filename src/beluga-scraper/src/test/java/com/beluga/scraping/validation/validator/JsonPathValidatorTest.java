package com.beluga.scraping.validation.validator;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EmptySource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JsonPathValidatorTest {

    private final JsonPathValidator validator = new JsonPathValidator();

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {
            "$",
            "$.products[*]",
            "$['some-name'][0]",
            "$.products[?(@.price > 10)]"
    })
    void shouldBeValid(final String jsonPath) {
        assertTrue(validator.isValid(jsonPath, null));
    }

    @ParameterizedTest
    @EmptySource
    @ValueSource(strings = {
            " ",
            "div.product",
            "/products",
            "$.",
            "$products",
            "$[",
            "$['name]",
            "$[99999999999]"
    })
    void shouldBeInvalid(final String jsonPath) {
        assertFalse(validator.isValid(jsonPath, null));
    }
}
