package com.beluga.properties.api.security.validation.annotation;

import com.beluga.properties.api.security.validation.validator.ApiSecurityKeyValidator;
import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.Retention;
import java.lang.annotation.Target;

import static java.lang.annotation.ElementType.FIELD;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

@Target(FIELD)
@Retention(RUNTIME)
@Constraint(validatedBy = ApiSecurityKeyValidator.class)
public @interface ValidApiSecurityKey {
    String message() default "Security key can only be null or not blank";
    Class<?>[] groups() default {};
    Class<? extends Payload>[] payload() default {};
}
