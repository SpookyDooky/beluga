package com.beluga.properties.http.proxy.validation.annotation;

import com.beluga.properties.http.proxy.validation.validator.ProxyValidator;
import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.Retention;
import java.lang.annotation.Target;

import static java.lang.annotation.ElementType.FIELD;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

/**
 * Validates whether a value is a valid proxy.
 */
@Target(FIELD)
@Retention(RUNTIME)
@Constraint(validatedBy = ProxyValidator.class)
public @interface Proxy {
    String message() default "Invalid proxy";
    Class<?>[] groups() default {};
    Class<? extends Payload>[] payload() default {};
}
