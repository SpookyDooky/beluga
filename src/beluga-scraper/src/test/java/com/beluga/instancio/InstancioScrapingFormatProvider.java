package com.beluga.instancio;

import com.beluga.model.job_definition.configuration.scraping_configuration.ScrapingFormat;
import org.instancio.Node;
import org.instancio.generator.Generator;
import org.instancio.generator.GeneratorSpec;
import org.instancio.generators.Generators;
import org.instancio.spi.InstancioServiceProvider;

import static com.beluga.model.job_definition.configuration.scraping_configuration.ScrapingFormat.HTML;

/**
 * Registers a generator for instancio that always generates {@link ScrapingFormat#HTML}.
 * Generated data points are HTML data points, which are only valid for the HTML format. Tests for the JSON format set it
 * explicitly.
 */
public class InstancioScrapingFormatProvider implements InstancioServiceProvider {

    @Override
    public GeneratorProvider getGeneratorProvider() {
        return new GeneratorProvider() {
            @Override
            public GeneratorSpec<?> getGenerator(final Node node, final Generators generators) {
                if (ScrapingFormat.class.equals(node.getTargetClass())) {
                    return (Generator<ScrapingFormat>) random -> HTML;
                }

                return null;
            }
        };
    }
}
