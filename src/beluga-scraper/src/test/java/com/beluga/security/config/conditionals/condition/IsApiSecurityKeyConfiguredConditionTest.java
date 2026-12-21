package com.beluga.security.config.conditionals.condition;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.core.env.Environment;
import org.springframework.core.type.AnnotatedTypeMetadata;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IsApiSecurityKeyConfiguredConditionTest {

    @Mock
    private ConditionContext context;
    @Mock
    private AnnotatedTypeMetadata metadata;
    @Mock
    private Environment environment;

    private final IsApiSecurityKeyConfiguredCondition condition = new IsApiSecurityKeyConfiguredCondition();

    @BeforeEach
    void setup() {
        when(context.getEnvironment()).thenReturn(environment);
    }

    @Test
    void shouldMatch() {
        when(environment.getProperty("beluga.api.security.key")).thenReturn("key");
        assertTrue(condition.matches(context, metadata));
    }

    @Test
    void shouldNotMatchWhenKeyIsNotConfigured() {
        when(environment.getProperty("beluga.api.security.key")).thenReturn(null);
        assertFalse(condition.matches(context, metadata));
    }
}