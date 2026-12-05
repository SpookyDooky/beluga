package com.beluga.properties.http.proxy.validation.validator;

import com.beluga.properties.http.proxy.validation.annotation.ValidProxyFile;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Predicate;

/**
 * Validates that the proxy file exists and is a readable, UTF-8 encoded regular file that contains at least one proxy,
 * and that every proxy in it is valid. Blank lines are skipped and whitespace around each line is ignored. Only the
 * first invalid proxy is reported, by its line number, never by its value, because a proxy can contain credentials.
 * Null and blank values are considered valid.
 */
public class ValidProxyFileValidator implements ConstraintValidator<ValidProxyFile, String> {

    private static final String UNREADABLE_FILE_MESSAGE = "The proxy file must exist and be readable";
    private static final String EMPTY_FILE_MESSAGE = "The proxy file must contain at least one proxy";
    private static final String NOT_UTF8_FILE_MESSAGE = "The proxy file must be UTF-8 encoded";
    private static final String INVALID_PROXY_MESSAGE = "The proxy on line %d is invalid";

    private final ProxyValidator proxyValidator = new ProxyValidator();

    @Override
    public boolean isValid(final String file,
                           final ConstraintValidatorContext context) {
        if (file == null || file.isBlank()) {
            return true;
        }

        try {
            final Path path = Path.of(file);

            if (!Files.isRegularFile(path) || !Files.isReadable(path)) {
                return invalid(context, UNREADABLE_FILE_MESSAGE);
            }

            return isValidProxies(path, context);
        } catch (final InvalidPathException e) {
            return invalid(context, UNREADABLE_FILE_MESSAGE);
        }
    }

    private boolean invalid(final ConstraintValidatorContext context,
                            final String message) {
        context.disableDefaultConstraintViolation();
        context.buildConstraintViolationWithTemplate(message)
                .addConstraintViolation();

        return false;
    }

    private boolean isValidProxies(final Path path,
                                   final ConstraintValidatorContext context) {
        try {
            final List<String> proxies = Files.readAllLines(path);

            if (!hasAnyProxies(proxies)) {
                return invalid(context, EMPTY_FILE_MESSAGE);
            }

            return isValidProxies(proxies, context);
        }  catch (final CharacterCodingException e) {
            return invalid(context, NOT_UTF8_FILE_MESSAGE);
        } catch (final IOException e) {
            throw new IllegalStateException("Failed to read the proxy file " + path + ".", e);
        }
    }

    private boolean hasAnyProxies(final List<String> proxies) {
        return !proxies.stream()
                .filter(Predicate.not(String::isBlank))
                .toList()
                .isEmpty();
    }

    private boolean isValidProxies(final List<String> proxies,
                                   final ConstraintValidatorContext context) {
        for (int index = 0; index < proxies.size(); index++) {
            final String proxy = proxies.get(index);

            if (!proxy.isBlank() && !proxyValidator.isValid(proxy.strip(), context)) {
                return invalid(context, INVALID_PROXY_MESSAGE.formatted(index + 1));
            }
        }

        return true;
    }
}
