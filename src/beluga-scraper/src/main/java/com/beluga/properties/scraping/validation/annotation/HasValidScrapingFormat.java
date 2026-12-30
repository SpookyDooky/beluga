package com.beluga.properties.scraping.validation.annotation;

import com.beluga.properties.scraping.validation.validator.HasValidScrapingFormatValidator;
import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.Retention;
import java.lang.annotation.Target;

import static java.lang.annotation.ElementType.TYPE;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

/**
 * Validates that the item selector and the data points fit the configured format.
 */
@Target(TYPE)
@Retention(RUNTIME)
@Constraint(validatedBy = HasValidScrapingFormatValidator.class)
public @interface HasValidScrapingFormat {
    String message() default "The item selector and data points must fit the format";
    Class<?>[] groups() default {};
    Class<? extends Payload>[] payload() default {};
}
