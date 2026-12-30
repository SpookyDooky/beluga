package com.beluga.model.job_definition.configuration.scraping_configuration.extraction_definition.json;

import com.beluga.test_utils.TestReflectionUtility;
import jakarta.persistence.DiscriminatorValue;
import org.junit.jupiter.api.Test;

import static com.beluga.model.job_definition.configuration.scraping_configuration.ExtractionType.JSON;
import static org.junit.jupiter.api.Assertions.assertEquals;

class JsonExtractionDefinitionTest {

    @Test
    void shouldHaveCorrectType() {
        final JsonExtractionDefinition definition = new JsonExtractionDefinition();
        assertEquals(JSON, definition.getType());
    }

    @Test
    void shouldHaveCorrectDiscriminatorValue() {
        final DiscriminatorValue discriminatorValue = TestReflectionUtility.assertAnnotationPresentOnClass(
                JsonExtractionDefinition.class,
                DiscriminatorValue.class
        );

        assertEquals("JSON", discriminatorValue.value());
    }
}