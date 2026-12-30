package com.beluga.properties.scraping.validation.validator;

import com.beluga.model.job_definition.configuration.scraping_configuration.ExtractionType;
import com.beluga.model.job_definition.configuration.scraping_configuration.ScrapingFormat;
import com.beluga.properties.scraping.ScrapingProperties;
import com.beluga.properties.scraping.extraction_configuration.ExtractionConfigurationProperties;
import com.beluga.properties.scraping.extraction_configuration.ExtractionTypeProperties;
import com.beluga.properties.scraping.validation.annotation.HasValidScrapingFormat;
import com.beluga.scraping.validation.validator.JsonPathValidator;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import static com.beluga.model.job_definition.configuration.scraping_configuration.ScrapingFormat.JSON;
import static java.util.function.Predicate.not;

/**
 * Validates that the item selector and the data points fit the format: HTML uses a CSS selector and every data point
 * type except json, JSON uses a JSONPath and only json data points.
 */
public class HasValidScrapingFormatValidator implements ConstraintValidator<HasValidScrapingFormat, ScrapingProperties> {

    @Override
    public boolean isValid(final ScrapingProperties scrapingProperties,
                           final ConstraintValidatorContext context) {
        if (scrapingProperties == null || scrapingProperties.getFormat() == null) {
            return true;
        }

        context.disableDefaultConstraintViolation();
        return hasValidDataPoints(scrapingProperties, context) && hasValidItemSelector(scrapingProperties, context);
    }

    private boolean hasValidItemSelector(final ScrapingProperties scrapingProperties,
                                         final ConstraintValidatorContext context) {
        final String itemSelector = scrapingProperties.getItemSelector();
        if (scrapingProperties.getFormat() != JSON || itemSelector == null || JsonPathValidator.isValid(itemSelector)) {
            return true;
        }

        addViolation(context, "itemSelector", "must be a valid JSONPath starting with $ when the format is JSON");
        return false;
    }

    private void addViolation(final ConstraintValidatorContext context,
                              final String property,
                              final String message) {
        context.buildConstraintViolationWithTemplate(message)
                .addPropertyNode(property)
                .addConstraintViolation();
    }

    private boolean hasValidDataPoints(final ScrapingProperties scrapingProperties,
                                       final ConstraintValidatorContext context) {
        final List<ExtractionConfigurationProperties> dataPoints = scrapingProperties.getDataPoints();
        final ScrapingFormat format = scrapingProperties.getFormat();

        final Set<ExtractionType> unsupportedTypes = dataPoints.stream()
                .filter(this::hasExactlyOneExtractionType)
                .map(ExtractionConfigurationProperties::getConfiguredExtractionType)
                .map(ExtractionTypeProperties::getType)
                .filter(not(format::supports))
                .collect(Collectors.toSet());

        unsupportedTypes.forEach(unsupportedType ->
                addViolation(context, "dataPoints", "Format " + format.name() + " does not support extraction type " + unsupportedType.name() + ".")
        );

        return unsupportedTypes.isEmpty();
    }

    private boolean hasExactlyOneExtractionType(final ExtractionConfigurationProperties extractionConfigurationProperties) {
        return extractionConfigurationProperties.getExtractionTypesByName()
                .values()
                .stream()
                .filter(Objects::nonNull)
                .count() == 1;
    }
}
