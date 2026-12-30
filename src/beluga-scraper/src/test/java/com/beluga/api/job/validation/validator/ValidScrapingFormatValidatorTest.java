package com.beluga.api.job.validation.validator;

import com.beluga.api.job.dto.write.WriteScrapingConfigurationDto;
import com.beluga.api.job.dto.write.extraction_configuration.image.WriteImageExtractionConfigurationDto;
import com.beluga.api.job.dto.write.extraction_configuration.json.WriteJsonExtractionConfigurationDto;
import com.beluga.api.job.dto.write.extraction_configuration.text.WriteTextExtractionConfigurationDto;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.instancio.Instancio;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;
import java.util.Set;

import static com.beluga.model.job_definition.configuration.scraping_configuration.ScrapingFormat.HTML;
import static com.beluga.model.job_definition.configuration.scraping_configuration.ScrapingFormat.JSON;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.instancio.Select.field;

class ValidScrapingFormatValidatorTest {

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
    void shouldBeValidForHtml() {
        final WriteScrapingConfigurationDto scrapingConfiguration = Instancio.of(WriteScrapingConfigurationDto.class)
                .set(field(WriteScrapingConfigurationDto::getFormat), HTML)
                .set(field(WriteScrapingConfigurationDto::getItemSelector), "div.product")
                .set(field(WriteScrapingConfigurationDto::getDataPoints), List.of(
                        Instancio.create(WriteTextExtractionConfigurationDto.class),
                        Instancio.create(WriteImageExtractionConfigurationDto.class)
                ))
                .create();

        assertThat(validator.validate(scrapingConfiguration)).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                    "$",
                    "$[*]",
                    "$.data.products[*]"
            }
    )
    void shouldBeValidForJson(final String itemSelector) {
        final WriteScrapingConfigurationDto scrapingConfiguration = Instancio.of(WriteScrapingConfigurationDto.class)
                .set(field(WriteScrapingConfigurationDto::getFormat), JSON)
                .set(field(WriteScrapingConfigurationDto::getItemSelector), itemSelector)
                .set(field(WriteScrapingConfigurationDto::getDataPoints), List.of(
                        Instancio.of(WriteJsonExtractionConfigurationDto.class)
                                .set(field(WriteJsonExtractionConfigurationDto::getPath), "$.price")
                                .create()
                ))
                .create();

        assertThat(validator.validate(scrapingConfiguration)).isEmpty();
    }

    @Test
    void shouldRejectEmptyItemSelectorForHtml() {
        final WriteScrapingConfigurationDto scrapingConfiguration = Instancio.of(WriteScrapingConfigurationDto.class)
                .set(field(WriteScrapingConfigurationDto::getFormat), HTML)
                .set(field(WriteScrapingConfigurationDto::getItemSelector), "")
                .set(field(WriteScrapingConfigurationDto::getDataPoints), List.of(
                        Instancio.create(WriteTextExtractionConfigurationDto.class)
                ))
                .create();

        final Set<ConstraintViolation<WriteScrapingConfigurationDto>> violations = validator.validate(scrapingConfiguration);

        assertThat(violations)
                .extracting(violation -> violation.getPropertyPath().toString(), ConstraintViolation::getMessage)
                .containsExactly(tuple("itemSelector", "must not be empty"));
    }

    @Test
    void shouldRejectItemSelectorThatIsNotJsonPathForJson() {
        final WriteScrapingConfigurationDto scrapingConfiguration = Instancio.of(WriteScrapingConfigurationDto.class)
                .set(field(WriteScrapingConfigurationDto::getFormat), JSON)
                .set(field(WriteScrapingConfigurationDto::getItemSelector), "div.product")
                .set(field(WriteScrapingConfigurationDto::getDataPoints), List.of(
                        Instancio.of(WriteJsonExtractionConfigurationDto.class)
                                .set(field(WriteJsonExtractionConfigurationDto::getPath), "$.price")
                                .create()
                ))
                .create();

        final Set<ConstraintViolation<WriteScrapingConfigurationDto>> violations = validator.validate(scrapingConfiguration);

        assertThat(violations)
                .extracting(violation -> violation.getPropertyPath().toString(), ConstraintViolation::getMessage)
                .containsExactly(tuple("itemSelector", "must be a valid JSONPath starting with $ when the format is JSON"));
    }

    @Test
    void shouldRejectJsonDataPointForHtml() {
        final WriteScrapingConfigurationDto scrapingConfiguration = Instancio.of(WriteScrapingConfigurationDto.class)
                .set(field(WriteScrapingConfigurationDto::getFormat), HTML)
                .set(field(WriteScrapingConfigurationDto::getItemSelector), "div.product")
                .set(field(WriteScrapingConfigurationDto::getDataPoints), List.of(
                        Instancio.create(WriteTextExtractionConfigurationDto.class),
                        Instancio.of(WriteJsonExtractionConfigurationDto.class)
                                .set(field(WriteJsonExtractionConfigurationDto::getPath), "$.price")
                                .create()
                ))
                .create();

        final Set<ConstraintViolation<WriteScrapingConfigurationDto>> violations = validator.validate(scrapingConfiguration);

        assertThat(violations)
                .extracting(violation -> violation.getPropertyPath().toString(), ConstraintViolation::getMessage)
                .containsExactly(tuple("dataPoints", "Format HTML does not support extraction type JSON."));
    }

    @Test
    void shouldRejectHtmlDataPointForJson() {
        final WriteScrapingConfigurationDto scrapingConfiguration = Instancio.of(WriteScrapingConfigurationDto.class)
                .set(field(WriteScrapingConfigurationDto::getFormat), JSON)
                .set(field(WriteScrapingConfigurationDto::getItemSelector), "$.products[*]")
                .set(field(WriteScrapingConfigurationDto::getDataPoints), List.of(
                        Instancio.create(WriteTextExtractionConfigurationDto.class)
                ))
                .create();

        final Set<ConstraintViolation<WriteScrapingConfigurationDto>> violations = validator.validate(scrapingConfiguration);

        assertThat(violations)
                .extracting(violation -> violation.getPropertyPath().toString(), ConstraintViolation::getMessage)
                .containsExactly(tuple("dataPoints", "Format JSON does not support extraction type TEXT."));
    }

    @Test
    void shouldRejectInvalidPathOfJsonDataPoint() {
        final WriteScrapingConfigurationDto scrapingConfiguration = Instancio.of(WriteScrapingConfigurationDto.class)
                .set(field(WriteScrapingConfigurationDto::getFormat), JSON)
                .set(field(WriteScrapingConfigurationDto::getItemSelector), "$.products[*]")
                .set(field(WriteScrapingConfigurationDto::getDataPoints), List.of(
                        Instancio.of(WriteJsonExtractionConfigurationDto.class)
                                .set(field(WriteJsonExtractionConfigurationDto::getPath), "price")
                                .create()
                ))
                .create();

        final Set<ConstraintViolation<WriteScrapingConfigurationDto>> violations = validator.validate(scrapingConfiguration);

        assertThat(violations)
                .extracting(violation -> violation.getPropertyPath().toString())
                .containsExactly("dataPoints[0].path");
    }
}
