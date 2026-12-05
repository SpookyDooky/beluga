package com.beluga.properties.http.proxy.validation.validator;

import com.beluga.properties.http.proxy.ProxyProperties;
import org.instancio.Instancio;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static org.instancio.Select.field;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HasOnlyOneProxySourceValidatorTest {

    private final HasOnlyOneProxySourceValidator validator = new HasOnlyOneProxySourceValidator();

    @ParameterizedTest
    @MethodSource
    void shouldBeValid(final ProxyProperties proxyProperties) {
        assertTrue(validator.isValid(proxyProperties, null));
    }

    static Stream<Arguments> shouldBeValid() {
        return Stream.of(
                Instancio.of(ProxyProperties.class)
                        .ignore(field(ProxyProperties::getFixed))
                        .create(),
                Instancio.of(ProxyProperties.class)
                        .ignore(field(ProxyProperties::getRotation))
                        .create()
        ).map(Arguments::of);
    }

    @ParameterizedTest
    @MethodSource
    void shouldBeInvalid(final ProxyProperties proxyProperties) {
        assertFalse(validator.isValid(proxyProperties, null));
    }

    static Stream<Arguments> shouldBeInvalid() {
        return Stream.of(
                Instancio.of(ProxyProperties.class)
                        .ignore(field(ProxyProperties::getRotation))
                        .ignore(field(ProxyProperties::getFixed))
                        .create(),
                Instancio.create(ProxyProperties.class)
        ).map(Arguments::of);
    }
}