package com.beluga.properties.http.proxy.validation.validator;

import jakarta.validation.ConstraintValidatorContext;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Answers.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class ProxyValidatorTest {

    private static final String INVALID_URL_MESSAGE = "The proxy must be a valid URL, for example http://proxy.example.com:3128";
    private static final String UNSUPPORTED_SCHEME_MESSAGE = "The proxy must start with http:// or socks5://";
    private static final String INVALID_HOST_MESSAGE = "The proxy must contain a valid host, IPv6 addresses must be enclosed in square brackets";
    private static final String INVALID_PORT_MESSAGE = "The proxy must contain a port between 1 and 65535";
    private static final String UNEXPECTED_PATH_MESSAGE = "The proxy must not contain a path, query or fragment";
    private static final String INVALID_CREDENTIALS_MESSAGE = "The proxy credentials must be in the form user:password";
    private static final String UNSUPPORTED_SOCKS_AUTHENTICATION_MESSAGE = "Authentication is not supported for socks5 proxies";

    @Mock(answer = RETURNS_DEEP_STUBS)
    private ConstraintValidatorContext context;

    private final ProxyValidator validator = new ProxyValidator();

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
            " "
    })
    void shouldBeValidForNullOrBlankProxy(final String proxy) {
        assertTrue(validator.isValid(proxy, context));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "http://proxy.example.com:3128",
            "HTTP://PROXY.EXAMPLE.COM:3128",
            "socks5://proxy.example.com:1080",
            "SOCKS5://proxy.example.com:1080",
            "http://10.0.0.5:8080",
            "socks5://[2001:db8::1]:1080",
            "http://localhost:1",
            "http://localhost:65535",
            "http://proxy.example.com:3128/"
    })
    void shouldBeValidForProxyWithoutCredentials(final String proxy) {
        assertTrue(validator.isValid(proxy, context));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "http://alice:secret@proxy.example.com:3128",
            "http://alice:secret@[2001:db8::1]:3128",
            "http://alice:s3cr%40t%3Ax@proxy.example.com:3128"
    })
    void shouldBeValidForProxyWithCredentials(final String proxy) {
        assertTrue(validator.isValid(proxy, context));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "http://proxy .example.com:3128",
            "http://[2001:db8::1:1080"
    })
    void shouldBeInvalidForMalformedUrl(final String proxy) {
        assertFalse(validator.isValid(proxy, context));
        verify(context).buildConstraintViolationWithTemplate(INVALID_URL_MESSAGE);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "https://proxy.example.com:3128",
            "socks4://proxy.example.com:1080",
            "ftp://proxy.example.com:21",
            "proxy.example.com:3128",
            "//proxy.example.com:3128"
    })
    void shouldBeInvalidForUnsupportedScheme(final String proxy) {
        assertFalse(validator.isValid(proxy, context));
        verify(context).buildConstraintViolationWithTemplate(UNSUPPORTED_SCHEME_MESSAGE);
    }

    /**
     * {@link java.net.URI} doesn't throw for these, it returns a {@code null} host instead. A non-numeric port ends up
     * here as well, because the authority as a whole can't be parsed.
     */
    @ParameterizedTest
    @ValueSource(strings = {
            "socks5://2001:db8::1:1080",
            "http://my_proxy.example.com:3128",
            "http://:3128",
            "http://proxy.example.com:abc"
    })
    void shouldBeInvalidForInvalidHost(final String proxy) {
        assertFalse(validator.isValid(proxy, context));
        verify(context).buildConstraintViolationWithTemplate(INVALID_HOST_MESSAGE);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "http://proxy.example.com",
            "http://proxy.example.com:",
            "http://proxy.example.com:0",
            "http://proxy.example.com:65536",
            "http://proxy.example.com:70000"
    })
    void shouldBeInvalidForMissingOrOutOfRangePort(final String proxy) {
        assertFalse(validator.isValid(proxy, context));
        verify(context).buildConstraintViolationWithTemplate(INVALID_PORT_MESSAGE);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "http://proxy.example.com:3128/path",
            "http://proxy.example.com:3128?key=value",
            "http://proxy.example.com:3128#fragment",
            "http://proxy.example.com:3128/path?key=value#fragment"
    })
    void shouldBeInvalidForPathQueryOrFragment(final String proxy) {
        assertFalse(validator.isValid(proxy, context));
        verify(context).buildConstraintViolationWithTemplate(UNEXPECTED_PATH_MESSAGE);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "http://alice@proxy.example.com:3128",
            "http://alice:@proxy.example.com:3128",
            "http://:secret@proxy.example.com:3128"
    })
    void shouldBeInvalidForIncompleteCredentials(final String proxy) {
        assertFalse(validator.isValid(proxy, context));
        verify(context).buildConstraintViolationWithTemplate(INVALID_CREDENTIALS_MESSAGE);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "socks5://alice:secret@proxy.example.com:1080",
            "SOCKS5://alice:secret@proxy.example.com:1080",
            "socks5://alice:secret@[2001:db8::1]:1080",
            "socks5://alice@proxy.example.com:1080"
    })
    void shouldBeInvalidForSocksProxyWithCredentials(final String proxy) {
        assertFalse(validator.isValid(proxy, context));
        verify(context).buildConstraintViolationWithTemplate(UNSUPPORTED_SOCKS_AUTHENTICATION_MESSAGE);
    }
}
