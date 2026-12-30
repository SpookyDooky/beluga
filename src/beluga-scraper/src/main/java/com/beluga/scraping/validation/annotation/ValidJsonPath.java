package com.beluga.scraping.validation.annotation;

import com.beluga.scraping.validation.validator.JsonPathValidator;
import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.Retention;
import java.lang.annotation.Target;

import static java.lang.annotation.ElementType.FIELD;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

/**
 * Validates that a string is a JSONPath that starts with $. Null is considered valid.
 */
@Target(FIELD)
@Retention(RUNTIME)
@Constraint(validatedBy = JsonPathValidator.class)
public @interface ValidJsonPath {
    String message() default "must be a valid JSONPath starting with $";
    Class<?>[] groups() default {};
    Class<? extends Payload>[] payload() default {};
}
