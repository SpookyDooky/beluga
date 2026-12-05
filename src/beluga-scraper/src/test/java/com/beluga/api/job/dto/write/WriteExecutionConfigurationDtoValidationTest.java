package com.beluga.api.job.dto.write;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.instancio.Instancio;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.instancio.Select.field;

class WriteExecutionConfigurationDtoValidationTest {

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
        final WriteExecutionConfigurationDto executionConfiguration = Instancio.of(WriteExecutionConfigurationDto.class)
                .set(field(WriteExecutionConfigurationDto::getTasksPerSecond), 0.1)
                .create();

        final Set<ConstraintViolation<WriteExecutionConfigurationDto>> violations = validator.validate(executionConfiguration);

        assertThat(violations).isEmpty();
    }

    @Test
    void shouldBeInvalidWhenTasksPerSecondIsNull() {
        final WriteExecutionConfigurationDto executionConfiguration = Instancio.of(WriteExecutionConfigurationDto.class)
                .ignore(field(WriteExecutionConfigurationDto::getTasksPerSecond))
                .create();

        final Set<ConstraintViolation<WriteExecutionConfigurationDto>> violations = validator.validate(executionConfiguration);

        assertThat(violations).singleElement()
                .extracting(ConstraintViolation::getMessage)
                .isEqualTo("must not be null");
    }

    @Test
    void shouldBeInvalidWhenTasksPerSecondIsZero() {
        final WriteExecutionConfigurationDto executionConfiguration = Instancio.of(WriteExecutionConfigurationDto.class)
                .set(field(WriteExecutionConfigurationDto::getTasksPerSecond), 0.0)
                .create();

        final Set<ConstraintViolation<WriteExecutionConfigurationDto>> violations = validator.validate(executionConfiguration);

        assertThat(violations).singleElement()
                .extracting(ConstraintViolation::getMessage)
                .isEqualTo("must be greater than 0");
    }

    @Test
    void shouldBeInvalidWhenTasksPerSecondIsNegative() {
        final WriteExecutionConfigurationDto executionConfiguration = Instancio.of(WriteExecutionConfigurationDto.class)
                .set(field(WriteExecutionConfigurationDto::getTasksPerSecond), -1.0)
                .create();

        final Set<ConstraintViolation<WriteExecutionConfigurationDto>> violations = validator.validate(executionConfiguration);

        assertThat(violations).singleElement()
                .extracting(ConstraintViolation::getMessage)
                .isEqualTo("must be greater than 0");
    }
}