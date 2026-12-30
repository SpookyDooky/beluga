package com.beluga.scraping.config;

import com.jayway.jsonpath.spi.json.Jackson3JsonNodeJsonProvider;
import com.jayway.jsonpath.spi.mapper.Jackson3MappingProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectMapper;

@Configuration
public class JsonPathConfig {

    /**
     * Uses its own copy of the {@link ObjectMapper} that reads floats as BigDecimal, so scraped numbers keep their exact
     * value. The copy is not a bean, so it can't be injected instead of the shared one by accident.
     */
    @Bean
    public com.jayway.jsonpath.Configuration jsonPathConfiguration(final ObjectMapper objectMapper) {
        final ObjectMapper bigDecimalObjectMapper = objectMapper.rebuild()
                .enable(DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
                .build();

        return com.jayway.jsonpath.Configuration.builder()
                .jsonProvider(new Jackson3JsonNodeJsonProvider(bigDecimalObjectMapper))
                .mappingProvider(new Jackson3MappingProvider(bigDecimalObjectMapper))
                .build();
    }
}
