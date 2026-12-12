package com.beluga.properties.http.proxy.validation.annotation;

import com.beluga.properties.http.proxy.validation.validator.ValidProxyFileValidator;
import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.Retention;
import java.lang.annotation.Target;

import static java.lang.annotation.ElementType.FIELD;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

/**
 * Validates whether a file exists, is readable and contains only valid proxies.
 */
@Target(FIELD)
@Retention(RUNTIME)
@Constraint(validatedBy = ValidProxyFileValidator.class)
public @interface ValidProxyFile {
    String message() default "Invalid proxy file";
    Class<?>[] groups() default {};
    Class<? extends Payload>[] payload() default {};
}
