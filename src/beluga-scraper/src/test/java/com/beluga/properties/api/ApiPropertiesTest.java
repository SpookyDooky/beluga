package com.beluga.properties.api;

import jakarta.validation.Valid;
import org.junit.jupiter.api.Test;
import org.springframework.validation.annotation.Validated;

import static com.beluga.test_utils.TestReflectionUtility.assertAnnotationPresentOnClass;
import static com.beluga.test_utils.TestReflectionUtility.assertAnnotationPresentOnField;

class ApiPropertiesTest {

    @Test
    void shouldHaveValidatedAnnotationOnClass() {
        assertAnnotationPresentOnClass(
                ApiProperties.class,
                Validated.class
        );
    }

    @Test
    void shouldHaveValidAnnotationOnSecurity() {
        assertAnnotationPresentOnField(
                "security",
                ApiProperties.class,
                Valid.class
        );
    }
}