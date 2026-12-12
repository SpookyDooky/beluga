package com.beluga.properties.http.proxy.validation.validator;

import jakarta.validation.ConstraintValidatorContext;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Answers.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class ValidProxyFileValidatorTest {

    private static final String UNREADABLE_FILE_MESSAGE = "The proxy file must exist and be readable";
    private static final String EMPTY_FILE_MESSAGE = "The proxy file must contain at least one proxy";
    private static final String NOT_UTF8_FILE_MESSAGE = "The proxy file must be UTF-8 encoded";
    private static final String INVALID_PORT_MESSAGE = "The proxy must contain a port between 1 and 65535";

    @TempDir
    private Path directory;

    @Mock(answer = RETURNS_DEEP_STUBS)
    private ConstraintValidatorContext context;

    private final ValidProxyFileValidator validator = new ValidProxyFileValidator();

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {
            " "
    })
    void shouldBeValidForNullOrBlankFile(final String file) {
        assertTrue(validator.isValid(file, context));
    }

    @Test
    void shouldBeValidForFileWithProxies() throws IOException {
        final Path file = Files.writeString(directory.resolve("proxies.txt"), """
                http://proxy.example.com:3128
                http://alice:secret@proxy.example.com:8080
                socks5://10.0.0.5:1080
                socks5://[2001:db8::1]:1080
                """);

        assertTrue(validator.isValid(file.toString(), context));
    }

    @Test
    void shouldBeValidForFileWithProxiesBetweenBlankLinesAndWhitespace() throws IOException {
        final Path file = Files.writeString(directory.resolve("proxies.txt"), "\n  \n  http://proxy.example.com:3128\t\n\r\n");

        assertTrue(validator.isValid(file.toString(), context));
    }

    @Test
    void shouldBeInvalidForMissingFile() {
        final Path file = directory.resolve("missing.txt");

        assertFalse(validator.isValid(file.toString(), context));
        verify(context).buildConstraintViolationWithTemplate(UNREADABLE_FILE_MESSAGE);
    }

    @Test
    void shouldBeInvalidForDirectory() {
        assertFalse(validator.isValid(directory.toString(), context));
        verify(context).buildConstraintViolationWithTemplate(UNREADABLE_FILE_MESSAGE);
    }

    @Test
    void shouldBeInvalidForInvalidPath() {
        assertFalse(validator.isValid("proxies\0.txt", context));
        verify(context).buildConstraintViolationWithTemplate(UNREADABLE_FILE_MESSAGE);
    }

    @Test
    void shouldBeInvalidForEmptyFile() throws IOException {
        final Path file = Files.createFile(directory.resolve("proxies.txt"));

        assertFalse(validator.isValid(file.toString(), context));
        verify(context).buildConstraintViolationWithTemplate(EMPTY_FILE_MESSAGE);
    }

    @Test
    void shouldBeInvalidForFileWithOnlyBlankLines() throws IOException {
        final Path file = Files.writeString(directory.resolve("proxies.txt"), "\n  \n\t\r\n");

        assertFalse(validator.isValid(file.toString(), context));
        verify(context).buildConstraintViolationWithTemplate(EMPTY_FILE_MESSAGE);
    }

    @Test
    void shouldBeInvalidForFileThatIsNotUtf8() throws IOException {
        final Path file = Files.write(
                directory.resolve("proxies.txt"),
                new byte[]{
                        (byte) 0xC3,
                        (byte) 0x28
                }
        );

        assertFalse(validator.isValid(file.toString(), context));
        verify(context).buildConstraintViolationWithTemplate(NOT_UTF8_FILE_MESSAGE);
    }

    @Test
    void shouldBeInvalidForFileWithInvalidProxy() throws IOException {
        final Path file = Files.writeString(directory.resolve("proxies.txt"), """
                http://proxy.example.com:3128

                http://proxy.example.com
                """);

        assertFalse(validator.isValid(file.toString(), context));
        verify(context).buildConstraintViolationWithTemplate(INVALID_PORT_MESSAGE);
        verify(context).buildConstraintViolationWithTemplate("The proxy on line 3 is invalid");
    }

    @Test
    void shouldOnlyReportFirstInvalidProxy() throws IOException {
        final Path file = Files.writeString(directory.resolve("proxies.txt"), """
                http://proxy.example.com
                ftp://proxy.example.com:21
                """);

        assertFalse(validator.isValid(file.toString(), context));
        verify(context).buildConstraintViolationWithTemplate("The proxy on line 1 is invalid");
        verify(context, never()).buildConstraintViolationWithTemplate("The proxy on line 2 is invalid");
    }

    @Test
    void shouldNotIncludeCredentialsInMessages() throws IOException {
        final Path file = Files.writeString(directory.resolve("proxies.txt"), "http://alice:secret@proxy.example.com\n");

        assertFalse(validator.isValid(file.toString(), context));

        final ArgumentCaptor<String> messageCaptor = ArgumentCaptor.forClass(String.class);
        verify(context, atLeastOnce()).buildConstraintViolationWithTemplate(messageCaptor.capture());
        assertThat(messageCaptor.getAllValues()).noneMatch(message -> message.contains("secret"));
    }
}
