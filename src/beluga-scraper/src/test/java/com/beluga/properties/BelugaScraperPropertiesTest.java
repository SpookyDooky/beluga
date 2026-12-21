package com.beluga.properties;

import com.beluga.properties.http.user_agent.UserAgentRotationStrategy;
import com.beluga.properties.scraping.extraction_configuration.AttributeExtractionConfigurationProperties;
import com.beluga.properties.scraping.extraction_configuration.DescriptionListExtractionConfigurationProperties;
import com.beluga.properties.scraping.extraction_configuration.ExtractionConfigurationProperties;
import com.beluga.properties.scraping.extraction_configuration.HtmlExtractionConfigurationProperties;
import com.beluga.properties.scraping.extraction_configuration.ImageExtractionConfigurationProperties;
import com.beluga.properties.scraping.extraction_configuration.TextExtractionConfigurationProperties;
import jakarta.validation.Valid;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static com.beluga.test_utils.TestReflectionUtility.assertAnnotationPresentOnField;
import static org.assertj.core.api.Assertions.assertThat;

class BelugaScraperPropertiesTest {
	
	private static final List<String> POSTGRESQL_PROPERTIES = List.of(
			"beluga.persistence.type=POSTGRESQL",
			"beluga.persistence.postgresql.username=username",
			"beluga.persistence.postgresql.password=password",
			"beluga.persistence.postgresql.url=http://localhost:1234"
	);
	
	private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
			.withUserConfiguration(TestConfig.class);

	@TempDir
	private Path directory;

	@Test
	void shouldBeValidated() {
		contextRunner.withPropertyValues(
				"beluga.jobs[0].name=name",
				"beluga.jobs[0].storage.format=JSON",
				"beluga.jobs[0].storage.folder=/scraping/"
		).run(context -> {
			assertThat(context).hasFailed();
		});
	}
	
	@Test
	void shouldValidateInnerPersistenceProperties() {
		contextRunner.withPropertyValues(
				"beluga.persistence.type=POSTGRESQL",
				"beluga.persistence.postgresql.username=username"
		).run(context -> {
			assertThat(context).hasFailed();
		});
	}
	
	@Test
	void shouldValidateInnerHttpProperties() {
		assertAnnotationPresentOnField("http", BelugaScraperProperties.class, Valid.class);
	}
	
	@Test
	void shouldValidateInnerApiProperties() {
		assertAnnotationPresentOnField(
				"api",
				BelugaScraperProperties.class,
				Valid.class
		);
	}
	
	@ParameterizedTest
	@ValueSource(strings = {"0B", "2147483647B", "3GB"})
	void shouldBeInvalidForMaxBodySizeOutOfRange(final String maxBodySize) {
		final List<String> properties = withPersistence(List.of(
				"beluga.http.max-body-size=" + maxBodySize
		));

		contextRunner.withPropertyValues(properties.toArray(new String[0])).run(context -> {
			assertThat(context).hasFailed();
			assertThat(context.getStartupFailure()).rootCause().hasMessageContaining("http.maxBodySize");
		});
	}

	@ParameterizedTest
	@ValueSource(strings = {"1B", "10MB", "2147483646B"})
	void shouldBeValidForMaxBodySizeInRange(final String maxBodySize) {
		final List<String> properties = withPersistence(List.of(
				"beluga.http.max-body-size=" + maxBodySize
		));

		contextRunner.withPropertyValues(properties.toArray(new String[0])).run(context -> {
			assertThat(context).hasNotFailed();
		});
	}

	@Test
	void shouldBeValidForUserAgentRotationFile() throws IOException {
		final Path file = Files.writeString(directory.resolve("user-agents.txt"), "Agent/1.0\n");
		final List<String> properties = withPersistence(List.of(
				"beluga.http.user-agent.rotation.file=" + file
		));

		contextRunner.withPropertyValues(properties.toArray(new String[0])).run(context -> {
			assertThat(context).hasNotFailed();
		});
	}

	@Test
	void shouldBeInvalidForUserAgentValueAndRotation() throws IOException {
		final Path file = Files.writeString(directory.resolve("user-agents.txt"), "Agent/1.0\n");
		final List<String> properties = withPersistence(List.of(
				"beluga.http.user-agent.fixed.value=Agent/1.0",
				"beluga.http.user-agent.rotation.file=" + file
		));

		contextRunner.withPropertyValues(properties.toArray(new String[0])).run(context -> {
			assertThat(context).hasFailed();
			assertThat(context.getStartupFailure()).rootCause()
					.hasMessageContaining("Only one of fixed and rotation can be configured for the user agent");
		});
	}

	@Test
	void shouldBeInvalidForMissingUserAgentRotationFile() {
		final Path file = directory.resolve("missing.txt");
		final List<String> properties = withPersistence(List.of(
				"beluga.http.user-agent.rotation.file=" + file
		));

		contextRunner.withPropertyValues(properties.toArray(new String[0])).run(context -> {
			assertThat(context).hasFailed();
			assertThat(context.getStartupFailure()).rootCause().hasMessageContaining("http.userAgent.rotation.file");
		});
	}

	@Test
	void shouldBeInvalidForEmptyUserAgentRotationFile() throws IOException {
		final Path file = Files.createFile(directory.resolve("user-agents.txt"));
		final List<String> properties = withPersistence(List.of(
				"beluga.http.user-agent.rotation.file=" + file
		));

		contextRunner.withPropertyValues(properties.toArray(new String[0])).run(context -> {
			assertThat(context).hasFailed();
			assertThat(context.getStartupFailure()).rootCause().hasMessageContaining("http.userAgent.rotation.file");
		});
	}

	@Test
	void shouldBindUserAgentRotationStrategy() throws IOException {
		final Path file = Files.writeString(directory.resolve("user-agents.txt"), "Agent/1.0\n");
		final List<String> properties = withPersistence(List.of(
				"beluga.http.user-agent.rotation.file=" + file,
				"beluga.http.user-agent.rotation.strategy=random"
		));

		contextRunner.withPropertyValues(properties.toArray(new String[0])).run(context -> {
			assertThat(context).hasNotFailed();
			assertThat(context.getBean(BelugaScraperProperties.class).getHttp().getUserAgent().getRotation().getStrategy())
					.isEqualTo(UserAgentRotationStrategy.RANDOM);
		});
	}

	@Test
	void shouldBindExtractionConfigurations() {
		final List<String> properties = withPersistence(List.of(
				"beluga.jobs[0].name=name",
				"beluga.jobs[0].scraping.item-selector=item",
				"beluga.jobs[0].scraping.data-points[0].text.selector=p.price",
				"beluga.jobs[0].scraping.data-points[0].text.field=price",
				"beluga.jobs[0].scraping.data-points[1].attribute.selector=a",
				"beluga.jobs[0].scraping.data-points[1].attribute.field=link",
				"beluga.jobs[0].scraping.data-points[1].attribute.attribute=href",
				"beluga.jobs[0].scraping.data-points[2].html.selector=div",
				"beluga.jobs[0].scraping.data-points[2].html.field=body",
				"beluga.jobs[0].scraping.data-points[3].image=",
				"beluga.jobs[0].scraping.data-points[4].description-list.selector=dl",
				"beluga.jobs[0].scraping.data-points[4].description-list.data-points[0].dt-value=Color",
				"beluga.jobs[0].scraping.data-points[4].description-list.data-points[0].field=color"
		));
		
		contextRunner.withPropertyValues(properties.toArray(new String[0])).run(context -> {
			assertThat(context).hasNotFailed();
			final List<ExtractionConfigurationProperties> dataPoints = context.getBean(BelugaScraperProperties.class)
					.getJobs().getFirst().getScraping().getDataPoints();
			
			assertThat(dataPoints).hasSize(5);
			assertThat(dataPoints.get(0).getConfiguredExtractionType()).isInstanceOfSatisfying(TextExtractionConfigurationProperties.class, text -> {
				assertThat(text.getSelector()).isEqualTo("p.price");
				assertThat(text.getField()).isEqualTo("price");
			});
			assertThat(dataPoints.get(1).getConfiguredExtractionType()).isInstanceOfSatisfying(AttributeExtractionConfigurationProperties.class, attribute -> {
				assertThat(attribute.getSelector()).isEqualTo("a");
				assertThat(attribute.getField()).isEqualTo("link");
				assertThat(attribute.getAttribute()).isEqualTo("href");
			});
			assertThat(dataPoints.get(2).getConfiguredExtractionType()).isInstanceOfSatisfying(HtmlExtractionConfigurationProperties.class, html -> {
				assertThat(html.getSelector()).isEqualTo("div");
				assertThat(html.getField()).isEqualTo("body");
			});
			assertThat(dataPoints.get(3).getConfiguredExtractionType()).isInstanceOf(ImageExtractionConfigurationProperties.class);
			assertThat(dataPoints.get(4).getConfiguredExtractionType()).isInstanceOfSatisfying(DescriptionListExtractionConfigurationProperties.class, descriptionList -> {
				assertThat(descriptionList.getSelector()).isEqualTo("dl");
				assertThat(descriptionList.getDataPoints()).singleElement().satisfies(dataPoint -> {
					assertThat(dataPoint.getDtValue()).isEqualTo("Color");
					assertThat(dataPoint.getField()).isEqualTo("color");
				});
			});
		});
	}
	
	@Test
	void shouldBindFractionalTasksPerSecond() {
		final List<String> properties = withPersistence(List.of(
				"beluga.jobs[0].name=name",
				"beluga.jobs[0].execution.tasks-per-second=0.5",
				"beluga.jobs[0].scraping.item-selector=selector",
				"beluga.jobs[0].scraping.data-points[0].text.selector=selector",
				"beluga.jobs[0].scraping.data-points[0].text.field=field"
		));

		contextRunner.withPropertyValues(properties.toArray(new String[0])).run(context -> {
			assertThat(context).hasNotFailed();
			assertThat(context.getBean(BelugaScraperProperties.class).getJobs().getFirst().getExecution().getTasksPerSecond())
					.isEqualTo(0.5);
		});
	}

	@Test
	void shouldStoreSourceByDefault() {
		final List<String> properties = withPersistence(List.of(
				"beluga.jobs[0].name=name",
				"beluga.jobs[0].scraping.item-selector=selector",
				"beluga.jobs[0].scraping.data-points[0].text.selector=selector",
				"beluga.jobs[0].scraping.data-points[0].text.field=field"
		));
		
		contextRunner.withPropertyValues(properties.toArray(new String[0])).run(context -> {
			assertThat(context).hasNotFailed();
			assertThat(context.getBean(BelugaScraperProperties.class).getJobs().getFirst().getScraping().isStoreSource())
					.isTrue();
		});
	}
	
	@Test
	void shouldBindStoreSource() {
		final List<String> properties = withPersistence(List.of(
				"beluga.jobs[0].name=name",
				"beluga.jobs[0].scraping.item-selector=selector",
				"beluga.jobs[0].scraping.store-source=false",
				"beluga.jobs[0].scraping.data-points[0].text.selector=selector",
				"beluga.jobs[0].scraping.data-points[0].text.field=field"
		));
		
		contextRunner.withPropertyValues(properties.toArray(new String[0])).run(context -> {
			assertThat(context).hasNotFailed();
			assertThat(context.getBean(BelugaScraperProperties.class).getJobs().getFirst().getScraping().isStoreSource())
					.isFalse();
		});
	}
	
	@ParameterizedTest
	@MethodSource
	void shouldBeInvalidForMisconfiguredJobProperties(final List<String> properties, final String expectedInvalidField) {
		contextRunner.withPropertyValues(
				properties.toArray(new String[0])
		).run(context -> {
			assertThat(context).hasFailed();
			assertThat(context.getStartupFailure()).rootCause().hasMessageContaining(expectedInvalidField);
		});
	}
	
	static Stream<Arguments> shouldBeInvalidForMisconfiguredJobProperties() {
		return Stream.of(
						Arguments.of(withPersistence(List.of(
								"beluga.jobs[0].name=name",
								"beluga.jobs[0].scraping.item-selector=selector",
								"beluga.jobs[0].scraping.data-points[0].text.selector=",
								"beluga.jobs[0].scraping.data-points[0].text.field=field"
						)), "jobs[0].scraping.dataPoints[0].text.selector"),
						Arguments.of(withPersistence(List.of(
								"beluga.jobs[0].name=",
								"beluga.jobs[0].scraping.item-selector=selector",
								"beluga.jobs[0].scraping.data-points[0].text.selector=selector",
								"beluga.jobs[0].scraping.data-points[0].text.field=field"
						)), "jobs[0].name"),
						Arguments.of(withPersistence(List.of(
								"beluga.jobs[0].name=name",
								"beluga.jobs[0].scraping.item-selector=",
								"beluga.jobs[0].scraping.data-points[0].text.selector=selector",
								"beluga.jobs[0].scraping.data-points[0].text.field=field"
						)), "jobs[0].scraping.itemSelector"),
						Arguments.of(withPersistence(List.of(
								"beluga.jobs[0].name=name",
								"beluga.jobs[0].scraping.item-selector=selector",
								"beluga.jobs[0].scraping.data-points[0].text.selector=selector",
								"beluga.jobs[0].scraping.data-points[0].text.field="
						)), "jobs[0].scraping.dataPoints[0].text.field"),
						Arguments.of(withPersistence(List.of(
								"beluga.jobs[0].name=name",
								"beluga.jobs[0].scraping.item-selector=selector",
								"beluga.jobs[0].scraping.data-points[0].text.selector=selector",
								"beluga.jobs[0].scraping.data-points[0].text.field=field",
								"beluga.jobs[0].scraping.data-points[0].image="
						)), "but found: [image, text]"),
						Arguments.of(withPersistence(List.of(
								"beluga.jobs[0].name=name",
								"beluga.jobs[0].execution.tasks-per-second=0",
								"beluga.jobs[0].scraping.item-selector=selector",
								"beluga.jobs[0].scraping.data-points[0].text.selector=selector",
								"beluga.jobs[0].scraping.data-points[0].text.field=field"
						)), "jobs[0].execution.tasksPerSecond"),
						Arguments.of(withPersistence(List.of(
								"beluga.jobs[0].name=name",
								"beluga.jobs[0].execution.tasks-per-second=-1",
								"beluga.jobs[0].scraping.item-selector=selector",
								"beluga.jobs[0].scraping.data-points[0].text.selector=selector",
								"beluga.jobs[0].scraping.data-points[0].text.field=field"
						)), "jobs[0].execution.tasksPerSecond")
		);
	}
	
	private static List<String> withPersistence(final List<String> properties) {
		final List<String> result = new ArrayList<>(properties);
		result.addAll(POSTGRESQL_PROPERTIES);
		return result;
	}
	
	@EnableConfigurationProperties(BelugaScraperProperties.class)
	static class TestConfig {
	
	}
}
