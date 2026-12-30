package com.beluga.instancio;

import com.beluga.api.job.dto.write.extraction_configuration.WriteExtractionConfigurationDto;
import com.beluga.model.job_definition.configuration.scraping_configuration.ExtractionType;
import org.instancio.Node;
import org.instancio.generator.Generator;
import org.instancio.generator.GeneratorSpec;
import org.instancio.generators.Generators;
import org.instancio.spi.InstancioServiceProvider;

/**
 * Registers a generator for instancio that gives every {@link WriteExtractionConfigurationDto} the type set by its
 * constructor. Instancio would otherwise overwrite it with a random {@link ExtractionType}.
 */
public class InstancioWriteExtractionTypeProvider implements InstancioServiceProvider {

    @Override
    public GeneratorProvider getGeneratorProvider() {
        return new GeneratorProvider() {
            @Override
            public GeneratorSpec<?> getGenerator(final Node node, final Generators generators) {
                if (ExtractionType.class.equals(node.getTargetClass()) && node.getParent() != null
                        && WriteExtractionConfigurationDto.class.isAssignableFrom(node.getParent().getTargetClass())) {
                    return (Generator<ExtractionType>) random -> getTypeSetByConstructor(node.getParent().getTargetClass());
                }

                return null;
            }
        };
    }

    private ExtractionType getTypeSetByConstructor(final Class<?> extractionConfigurationClass) {
        try {
            return ((WriteExtractionConfigurationDto) extractionConfigurationClass.getDeclaredConstructor().newInstance()).getType();
        } catch (final ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }
}
