package com.beluga.security.config.conditionals.annotation;

import com.beluga.security.config.conditionals.condition.IsApiSecurityKeyConfiguredCondition;
import org.springframework.context.annotation.Conditional;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.Target;

import static java.lang.annotation.RetentionPolicy.RUNTIME;

/**
 * Conditional annotation which checks if an API security key is configured.
 */
@Target({ElementType.TYPE, ElementType.METHOD})
@Retention(RUNTIME)
@Documented
@Conditional(IsApiSecurityKeyConfiguredCondition.class)
public @interface IsApiSecurityKeyConfigured {
}