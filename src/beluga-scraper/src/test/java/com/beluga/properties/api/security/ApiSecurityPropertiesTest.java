package com.beluga.properties.api.security;

import com.beluga.properties.api.security.validation.annotation.ValidApiSecurityKey;
import org.junit.jupiter.api.Test;
import org.springframework.validation.annotation.Validated;

import static com.beluga.test_utils.TestReflectionUtility.assertAnnotationPresentOnClass;
import static com.beluga.test_utils.TestReflectionUtility.assertAnnotationPresentOnField;

class ApiSecurityPropertiesTest {

    @Test
    void shouldHaveValidatedAnnotationOnClass() {
        assertAnnotationPresentOnClass(
                ApiSecurityProperties.class,
                Validated.class
        );
    }

    @Test
    void shouldHaveValidApiSecurityKeyAnnotationOnKey() {
        assertAnnotationPresentOnField(
                "key",
                ApiSecurityProperties.class,
                ValidApiSecurityKey.class
        );
    }
}