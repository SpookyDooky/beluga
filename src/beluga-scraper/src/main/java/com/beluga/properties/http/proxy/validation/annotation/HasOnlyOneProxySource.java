package com.beluga.properties.http.proxy.validation.annotation;

import com.beluga.properties.http.proxy.validation.validator.HasOnlyOneProxySourceValidator;
import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.Retention;
import java.lang.annotation.Target;

import static java.lang.annotation.ElementType.TYPE;
import static java.lang.annotation.RetentionPolicy.RUNTIME;

@Target(TYPE)
@Retention(RUNTIME)
@Constraint(validatedBy = HasOnlyOneProxySourceValidator.class)
public @interface HasOnlyOneProxySource {
    String message() default "Exactly one of fixed or rotation has to be configured for proxy";
    Class<?>[] groups() default {};
    Class<? extends Payload>[] payload() default {};
}
