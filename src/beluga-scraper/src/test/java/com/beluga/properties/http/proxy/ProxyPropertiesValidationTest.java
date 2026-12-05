package com.beluga.properties.http.proxy;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.instancio.Instancio;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.instancio.Select.field;

class ProxyPropertiesValidationTest {

    private static ValidatorFactory validatorFactory;
    private static Validator validator;

    @BeforeAll
    static void setUp() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        validator = validatorFactory.getValidator();
    }

    @AfterAll
    static void tearDown() {
        validatorFactory.close();
    }

    @Test
    void shouldBeValid() {
        final ProxyProperties proxyProperties = Instancio.of(ProxyProperties.class)
                .ignore(field(ProxyProperties::getRotation))
                .create();

        assertThat(validator.validate(proxyProperties)).isEmpty();
    }

    @Test
    void shouldBeInvalidWhenFixedAndRotationHaveBeenConfigured() {
        final ProxyProperties proxyProperties = Instancio.create(ProxyProperties.class);

        assertThat(validator.validate(proxyProperties))
                .singleElement()
                .extracting(ConstraintViolation::getMessage)
                .isEqualTo("Exactly one of fixed or rotation has to be configured for proxy");
    }
}