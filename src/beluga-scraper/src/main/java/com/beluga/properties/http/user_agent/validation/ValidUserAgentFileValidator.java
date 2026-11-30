package com.beluga.properties.http.user_agent.validation;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;

/**
 * Validates that the user agent file exists and is a readable, UTF-8 encoded regular file that contains at least one user
 * agent. Blank lines are not user agents, therefore a file with only blank lines is invalid. The whole file is decoded, so
 * a file with an invalid byte anywhere is invalid. Null and blank values are considered valid.
 */
public class ValidUserAgentFileValidator implements ConstraintValidator<ValidUserAgentFile, String> {

	private static final String UNREADABLE_FILE_MESSAGE = "The user agent file must exist and be readable";
	private static final String EMPTY_FILE_MESSAGE = "The user agent file must contain at least one user agent";
	private static final String NOT_UTF8_FILE_MESSAGE = "The user agent file must be UTF-8 encoded";

	@Override
	public boolean isValid(final String file,
	                       final ConstraintValidatorContext constraintValidatorContext) {
		if (file == null || file.isBlank()) {
			return true;
		}

		final Path path;
		try {
			path = Path.of(file);
		} catch (final InvalidPathException e) {
			return invalid(constraintValidatorContext, UNREADABLE_FILE_MESSAGE);
		}

		if (!Files.isRegularFile(path) || !Files.isReadable(path)) {
			return invalid(constraintValidatorContext, UNREADABLE_FILE_MESSAGE);
		}

		try {
			if (!containsUserAgent(path)) {
				return invalid(constraintValidatorContext, EMPTY_FILE_MESSAGE);
			}
		} catch (final CharacterCodingException e) {
			return invalid(constraintValidatorContext, NOT_UTF8_FILE_MESSAGE);
		} catch (final IOException e) {
			throw new IllegalStateException("Failed to read the user agent file " + path + ".", e);
		}

		return true;
	}

	private boolean containsUserAgent(final Path path) throws IOException {
		return Files.readAllLines(path).stream()
				.anyMatch(line -> !line.isBlank());
	}

	private boolean invalid(final ConstraintValidatorContext constraintValidatorContext,
	                        final String message) {
		constraintValidatorContext.disableDefaultConstraintViolation();
		constraintValidatorContext.buildConstraintViolationWithTemplate(message)
				.addConstraintViolation();

		return false;
	}
}
