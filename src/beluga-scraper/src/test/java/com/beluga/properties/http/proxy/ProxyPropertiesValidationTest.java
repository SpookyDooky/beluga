package com.beluga.properties.http.proxy;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.instancio.Instancio;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.instancio.Select.field;

class ProxyPropertiesValidationTest {

    private static ValidatorFactory validatorFactory;
    private static Validator validator;

    @TempDir
    private Path directory;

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
                .set(field(FixedProxyProperties::getValue), "http://proxy.example.com:3128")
                .create();

        assertThat(validator.validate(proxyProperties)).isEmpty();
    }

    @Test
    void shouldBeInvalidWhenFixedAndRotationHaveBeenConfigured() throws IOException {
        final Path file = Files.writeString(directory.resolve("proxies.txt"), "http://proxy.example.com:3128\n");
        final ProxyProperties proxyProperties = Instancio.of(ProxyProperties.class)
                .set(field(FixedProxyProperties::getValue), "http://proxy.example.com:3128")
                .set(field(ProxyRotationProperties::getFile), file.toString())
                .create();

        assertThat(validator.validate(proxyProperties))
                .singleElement()
                .extracting(ConstraintViolation::getMessage)
                .isEqualTo("Exactly one of fixed or rotation has to be configured for proxy");
    }
}