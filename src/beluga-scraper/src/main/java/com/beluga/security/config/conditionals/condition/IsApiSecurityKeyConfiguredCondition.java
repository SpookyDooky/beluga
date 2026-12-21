package com.beluga.security.config.conditionals.condition;

import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.env.Environment;
import org.springframework.core.type.AnnotatedTypeMetadata;

/**
 * Matches when an API security key is configured. A blank key isn't checked here, because validation of the
 * properties already stops startup for it.
 */
public class IsApiSecurityKeyConfiguredCondition implements Condition {

    @Override
    public boolean matches(final ConditionContext context,
                           final AnnotatedTypeMetadata metadata) {
        final Environment environment = context.getEnvironment();
        final String securityKey = environment.getProperty("beluga.api.security.key");

        return securityKey != null;
    }
}