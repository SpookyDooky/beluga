package com.beluga.scraping.validation.validator;

import com.beluga.scraping.validation.annotation.ValidJsonPath;
import com.jayway.jsonpath.InvalidPathException;
import com.jayway.jsonpath.JsonPath;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

public class JsonPathValidator implements ConstraintValidator<ValidJsonPath, String> {

    private static final String ROOT = "$";

    @Override
    public boolean isValid(final String jsonPath,
                           final ConstraintValidatorContext context) {
        return jsonPath == null || isValid(jsonPath);
    }

    /**
     * The library adds a missing $ itself, which would make a CSS selector such as div.product valid.
     */
    public static boolean isValid(final String value) {
        return value.startsWith(ROOT) && compiles(value);
    }

    private static boolean compiles(final String value) {
        try {
            JsonPath.compile(value);
            return true;
        } catch (final InvalidPathException exception) {
            return false;
        }
    }
}
