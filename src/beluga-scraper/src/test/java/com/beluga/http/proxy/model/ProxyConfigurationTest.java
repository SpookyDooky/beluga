package com.beluga.http.proxy.model;

import org.instancio.Instancio;
import org.junit.jupiter.api.Test;

import static org.instancio.Select.field;
import static org.junit.jupiter.api.Assertions.*;

class ProxyConfigurationTest {

    @Test
    void shouldHasCredentials() {
        final ProxyConfiguration proxyConfiguration = Instancio.create(ProxyConfiguration.class);

        assertTrue(proxyConfiguration.hasCredentials());
    }

    @Test
    void shouldNotHasCredentials() {
        final ProxyConfiguration proxyConfiguration = Instancio.of(ProxyConfiguration.class)
                .ignore(field(ProxyConfiguration::getCredentials))
                .create();

        assertFalse(proxyConfiguration.hasCredentials());
    }
}