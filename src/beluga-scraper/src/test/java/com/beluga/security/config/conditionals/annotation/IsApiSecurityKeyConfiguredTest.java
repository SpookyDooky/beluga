package com.beluga.security.config.conditionals.annotation;

import com.beluga.security.config.conditionals.condition.IsApiSecurityKeyConfiguredCondition;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Conditional;

import static com.beluga.test_utils.TestReflectionUtility.assertAnnotationPresentOnClass;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;

class IsApiSecurityKeyConfiguredTest {

    @Test
    void shouldBeConditionalOnIsApiSecurityKeyConfiguredCondition() {
        final Conditional conditional = assertAnnotationPresentOnClass(
                IsApiSecurityKeyConfigured.class,
                Conditional.class
        );

        assertArrayEquals(new Class<?>[]{IsApiSecurityKeyConfiguredCondition.class}, conditional.value());
    }
}