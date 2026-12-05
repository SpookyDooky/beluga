package com.beluga.properties.http.proxy.validation.validator;

import com.beluga.properties.http.proxy.validation.annotation.Proxy;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Set;

/**
 * Validates whether a given proxy value is valid.
 * The expected format is scheme://user:pass@host:port.
 */
@Component
public class ProxyValidator implements ConstraintValidator<Proxy, String> {

    // Messages
    private static final String INVALID_URL_MESSAGE = "The proxy must be a valid URL, for example http://proxy.example.com:3128";
    private static final String UNSUPPORTED_SCHEME_MESSAGE = "The proxy must start with http:// or socks5://";
    private static final String INVALID_HOST_MESSAGE = "The proxy must contain a valid host, IPv6 addresses must be enclosed in square brackets";
    private static final String INVALID_PORT_MESSAGE = "The proxy must contain a port between 1 and 65535";
    private static final String UNEXPECTED_PATH_MESSAGE = "The proxy must not contain a path, query or fragment";
    private static final String INVALID_CREDENTIALS_MESSAGE = "The proxy credentials must be in the form user:password";
    private static final String UNSUPPORTED_SOCKS_AUTHENTICATION_MESSAGE = "Authentication is not supported for socks5 proxies";

    private static final Set<String> SUPPORTED_SCHEMES = Set.of(
            "http",
            "socks5"
    );

    private static final int MINIMUM_PORT_NUMBER = 1;
    private static final int MAXIMUM_PORT_NUMBER = 65_535;

    private static final Set<String> ALLOWED_PATHS = Set.of("/");

    @Override
    public boolean isValid(final String value,
                           final ConstraintValidatorContext context) {
        if (value == null || value.isBlank()) {
            return true;
        }

        try {
            final URI proxy = new URI(value);

            return isValidScheme(proxy, context) &&
                    isValidHost(proxy, context) &&
                    isValidPort(proxy, context) &&
                    isSupportedAuthentication(proxy, context) &&
                    isValidCredentials(proxy, context) &&
                    isValidPath(proxy, context) &&
                    isValidQueryParameters(proxy, context) &&
                    isValidFragment(proxy, context);
        } catch (final URISyntaxException e) {
            addViolation(INVALID_URL_MESSAGE, context);
            return false;
        }
    }

    private boolean isValidScheme(final URI proxy,
                                  final ConstraintValidatorContext context) {
        final String scheme = proxy.getScheme();

        if (scheme == null || !SUPPORTED_SCHEMES.contains(scheme.toLowerCase())) {
            addViolation(UNSUPPORTED_SCHEME_MESSAGE, context);
            return false;
        }

        return true;
    }

    private void addViolation(final String message,
                              final ConstraintValidatorContext context) {
        context.disableDefaultConstraintViolation();
        context.buildConstraintViolationWithTemplate(message)
                .addConstraintViolation();
    }

    private boolean isValidHost(final URI proxy,
                                final ConstraintValidatorContext context) {
        final String host = proxy.getHost();

        if (host == null) {
            addViolation(INVALID_HOST_MESSAGE, context);
            return false;
        }

        return true;
    }

    private boolean isValidPort(final URI proxy,
                                final ConstraintValidatorContext context) {
        final int port = proxy.getPort();

        if (port >= MINIMUM_PORT_NUMBER &&  port <= MAXIMUM_PORT_NUMBER) {
            return true;
        }

        addViolation(INVALID_PORT_MESSAGE, context);
        return false;
    }

    private boolean isSupportedAuthentication(final URI proxy,
                                              final ConstraintValidatorContext context) {
        final boolean isSocksProxy = "socks5".equalsIgnoreCase(proxy.getScheme());

        if (isSocksProxy && proxy.getRawUserInfo() != null) {
            addViolation(UNSUPPORTED_SOCKS_AUTHENTICATION_MESSAGE, context);
            return false;
        }

        return true;
    }

    private boolean isValidCredentials(final URI proxy,
                                       final ConstraintValidatorContext context) {
        final String credentials = proxy.getRawUserInfo();

        if (credentials != null) {
            final String[] credentialParts = credentials.split(":");

            if (credentialParts.length < 2 || credentialParts[0].isBlank()) {
                addViolation(INVALID_CREDENTIALS_MESSAGE, context);
                return false;
            }
        }

        return true;
    }

    private boolean isValidPath(final URI proxy,
                                final ConstraintValidatorContext context) {
        final String path = proxy.getRawPath();

        if (path != null && !path.isBlank() && !ALLOWED_PATHS.contains(path)) {
            addViolation(UNEXPECTED_PATH_MESSAGE, context);
            return false;
        }

        return true;
    }

    private boolean isValidQueryParameters(final URI proxy,
                                           final ConstraintValidatorContext context) {
        final String queryParameters = proxy.getRawQuery();

        if (queryParameters != null && !queryParameters.isBlank()) {
            addViolation(UNEXPECTED_PATH_MESSAGE, context);
            return false;
        }

        return true;
    }

    private boolean isValidFragment(final URI proxy,
                                    final ConstraintValidatorContext context) {
        final String fragment = proxy.getRawFragment();

        if (fragment != null && !fragment.isBlank()) {
            addViolation(UNEXPECTED_PATH_MESSAGE, context);
            return false;
        }

        return true;
    }
}
