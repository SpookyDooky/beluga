package com.beluga.api.job.validation.validator;

import com.beluga.api.job.dto.write.WriteScrapingConfigurationDto;
import com.beluga.api.job.dto.write.extraction_configuration.WriteExtractionConfigurationDto;
import com.beluga.api.job.validation.annotation.ValidScrapingFormat;
import com.beluga.model.job_definition.configuration.scraping_configuration.ExtractionType;
import com.beluga.model.job_definition.configuration.scraping_configuration.ScrapingFormat;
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
 * type except JSON, JSON uses a JSONPath and only JSON data points.
 */
public class ValidScrapingFormatValidator implements ConstraintValidator<ValidScrapingFormat, WriteScrapingConfigurationDto> {

    @Override
    public boolean isValid(final WriteScrapingConfigurationDto scrapingConfiguration,
                           final ConstraintValidatorContext context) {
        if (scrapingConfiguration == null || scrapingConfiguration.getFormat() == null) {
            return true;
        }

        context.disableDefaultConstraintViolation();
        return hasValidDataPoints(scrapingConfiguration, context) && hasValidItemSelector(scrapingConfiguration, context);
    }

    private boolean hasValidItemSelector(final WriteScrapingConfigurationDto scrapingConfiguration,
                                         final ConstraintValidatorContext context) {
        final String itemSelector = scrapingConfiguration.getItemSelector();
        if (scrapingConfiguration.getFormat() != JSON || itemSelector == null || JsonPathValidator.isValid(itemSelector)) {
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

    private boolean hasValidDataPoints(final WriteScrapingConfigurationDto scrapingConfiguration,
                                       final ConstraintValidatorContext context) {
        if (!scrapingConfiguration.hasDataPoints()) {
            return true;
        }

        final List<WriteExtractionConfigurationDto> dataPoints = scrapingConfiguration.getDataPoints();
        final ScrapingFormat format = scrapingConfiguration.getFormat();

        final Set<ExtractionType> unsupportedTypes = dataPoints.stream()
                .filter(Objects::nonNull)
                .map(WriteExtractionConfigurationDto::getType)
                .filter(not(format::supports))
                .collect(Collectors.toSet());

        unsupportedTypes.forEach(unsupportedType ->
                addViolation(context, "dataPoints", "Format " + format.name() + " does not support extraction type " + unsupportedType.name() + ".")
        );

        return unsupportedTypes.isEmpty();
    }
}
