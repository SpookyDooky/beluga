package com.beluga.properties.api.security;

import com.beluga.properties.api.security.validation.annotation.ValidApiSecurityKey;
import org.instancio.Instancio;
import org.junit.jupiter.api.Test;
import org.springframework.validation.annotation.Validated;

import static com.beluga.test_utils.TestReflectionUtility.assertAnnotationPresentOnClass;
import static com.beluga.test_utils.TestReflectionUtility.assertAnnotationPresentOnField;
import static org.instancio.Select.field;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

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

    @Test
    void shouldHasKey() {
        final ApiSecurityProperties apiSecurityProperties = Instancio.create(ApiSecurityProperties.class);

        assertTrue(apiSecurityProperties.hasKey());
    }

    @Test
    void shouldNotHasKey() {
        final ApiSecurityProperties apiSecurityProperties = Instancio.of(ApiSecurityProperties.class)
                .ignore(field(ApiSecurityProperties::getKey))
                .create();

        assertFalse(apiSecurityProperties.hasKey());
    }
}