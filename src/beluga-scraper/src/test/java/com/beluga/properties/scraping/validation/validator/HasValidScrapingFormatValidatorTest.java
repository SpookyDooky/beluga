package com.beluga.properties.scraping.validation.validator;

import com.beluga.properties.scraping.ScrapingProperties;
import com.beluga.properties.scraping.extraction_configuration.ExtractionConfigurationProperties;
import com.beluga.scraping.validation.validator.JsonPathValidator;
import jakarta.validation.ConstraintValidatorContext;
import org.instancio.Instancio;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static com.beluga.model.job_definition.configuration.scraping_configuration.ScrapingFormat.HTML;
import static com.beluga.model.job_definition.configuration.scraping_configuration.ScrapingFormat.JSON;
import static org.instancio.Select.field;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Answers.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class HasValidScrapingFormatValidatorTest {

    @Mock(answer = RETURNS_DEEP_STUBS)
    private ConstraintValidatorContext context;

    private final HasValidScrapingFormatValidator validator = new HasValidScrapingFormatValidator();

    @Test
    void shouldBeValidForHtml() {
        final ScrapingProperties scrapingProperties = Instancio.of(ScrapingProperties.class)
                .set(field(ScrapingProperties::getFormat), HTML)
                .set(field(ScrapingProperties::getDataPoints), List.of(
                        Instancio.of(ExtractionConfigurationProperties.class)
                                .ignore(field(ExtractionConfigurationProperties::getAttribute))
                                .ignore(field(ExtractionConfigurationProperties::getDescriptionList))
                                .ignore(field(ExtractionConfigurationProperties::getHtml))
                                .ignore(field(ExtractionConfigurationProperties::getImage))
                                .ignore(field(ExtractionConfigurationProperties::getJson))
                                .create()
                ))
                .create();

        assertTrue(validator.isValid(scrapingProperties, context));
    }

    @Test
    void shouldBeValidForJson() {
        final ScrapingProperties scrapingProperties = Instancio.of(ScrapingProperties.class)
                .set(field(ScrapingProperties::getFormat), JSON)
                .set(field(ScrapingProperties::getDataPoints), List.of(
                        Instancio.of(ExtractionConfigurationProperties.class)
                                .ignore(field(ExtractionConfigurationProperties::getAttribute))
                                .ignore(field(ExtractionConfigurationProperties::getDescriptionList))
                                .ignore(field(ExtractionConfigurationProperties::getHtml))
                                .ignore(field(ExtractionConfigurationProperties::getImage))
                                .ignore(field(ExtractionConfigurationProperties::getText))
                                .create()
                ))
                .create();

        try (final MockedStatic<JsonPathValidator> jsonPathValidator = mockStatic(JsonPathValidator.class)) {
            jsonPathValidator.when(() -> JsonPathValidator.isValid(scrapingProperties.getItemSelector())).thenReturn(true);

            assertTrue(validator.isValid(scrapingProperties, context));
        }
    }

    @Test
    void shouldRejectItemSelectorThatIsNotJsonPathForJson() {
        final ScrapingProperties scrapingProperties = Instancio.of(ScrapingProperties.class)
                .set(field(ScrapingProperties::getFormat), JSON)
                .set(field(ScrapingProperties::getDataPoints), List.of())
                .create();

        try (final MockedStatic<JsonPathValidator> jsonPathValidator = mockStatic(JsonPathValidator.class)) {
            jsonPathValidator.when(() -> JsonPathValidator.isValid(scrapingProperties.getItemSelector())).thenReturn(false);

            assertFalse(validator.isValid(scrapingProperties, context));
            verify(context).buildConstraintViolationWithTemplate("must be a valid JSONPath starting with $ when the format is JSON");
        }
    }

    @Test
    void shouldRejectJsonDataPointForHtml() {
        final ScrapingProperties scrapingProperties = Instancio.of(ScrapingProperties.class)
                .set(field(ScrapingProperties::getFormat), HTML)
                .set(field(ScrapingProperties::getDataPoints), List.of(
                        Instancio.of(ExtractionConfigurationProperties.class)
                                .ignore(field(ExtractionConfigurationProperties::getAttribute))
                                .ignore(field(ExtractionConfigurationProperties::getDescriptionList))
                                .ignore(field(ExtractionConfigurationProperties::getHtml))
                                .ignore(field(ExtractionConfigurationProperties::getImage))
                                .ignore(field(ExtractionConfigurationProperties::getText))
                                .create()
                ))
                .create();

        assertFalse(validator.isValid(scrapingProperties, context));
        verify(context).buildConstraintViolationWithTemplate("Format HTML does not support extraction type JSON.");
    }

    @Test
    void shouldRejectHtmlDataPointForJson() {
        final ScrapingProperties scrapingProperties = Instancio.of(ScrapingProperties.class)
                .set(field(ScrapingProperties::getFormat), JSON)
                .set(field(ScrapingProperties::getDataPoints), List.of(
                        Instancio.of(ExtractionConfigurationProperties.class)
                                .ignore(field(ExtractionConfigurationProperties::getAttribute))
                                .ignore(field(ExtractionConfigurationProperties::getDescriptionList))
                                .ignore(field(ExtractionConfigurationProperties::getHtml))
                                .ignore(field(ExtractionConfigurationProperties::getImage))
                                .ignore(field(ExtractionConfigurationProperties::getJson))
                                .create()
                ))
                .create();

        assertFalse(validator.isValid(scrapingProperties, context));
        verify(context).buildConstraintViolationWithTemplate("Format JSON does not support extraction type TEXT.");
    }
}
