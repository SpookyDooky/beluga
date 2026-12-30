package com.beluga.api.job.controller;

import com.beluga.api.job.dto.base.BaseJobDefinitionDto;
import com.beluga.api.job.dto.read.ReadJobDefinitionDto;
import com.beluga.api.job.dto.write.WriteJobDefinitionDto;
import com.beluga.api.job.dto.write.WriteScrapingConfigurationDto;
import com.beluga.api.job.dto.write.extraction_configuration.description_list.WriteDescriptionListExtractionConfigurationDto;
import com.beluga.api.job.dto.write.extraction_configuration.description_list.WriteDescriptionListExtractionDataPointConfigurationDto;
import com.beluga.api.job.dto.write.extraction_configuration.json.WriteJsonExtractionConfigurationDto;
import com.beluga.api.job.dto.write.extraction_configuration.text.WriteTextExtractionConfigurationDto;
import com.beluga.integration_test.BaseIntegrationTest;
import org.instancio.Instancio;
import org.junit.jupiter.api.TestTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.List;

import static com.beluga.model.job_definition.configuration.scraping_configuration.ScrapingFormat.JSON;
import static org.hamcrest.CoreMatchers.hasItem;
import static org.hamcrest.CoreMatchers.is;
import static org.hamcrest.CoreMatchers.isA;
import static org.hamcrest.CoreMatchers.not;
import static org.hamcrest.CoreMatchers.notNullValue;
import static org.hamcrest.Matchers.emptyString;
import static org.hamcrest.Matchers.hasSize;
import static org.instancio.Select.field;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
public class JobControllerIntegrationTest extends BaseIntegrationTest {
	
	@Autowired
	private MockMvc mvc;
	@Autowired
	private ObjectMapper objectMapper;
	@Autowired
	private JdbcTemplate jdbcTemplate;
	
	@TestTemplate
	void shouldCreateJob() throws Exception {
		final WriteJobDefinitionDto jobDefinition = Instancio.create(WriteJobDefinitionDto.class);
		
		// Account for async application configuration
		Thread.sleep(250);
		
		mvc.perform(post("/jobs")
						.content(objectMapper.writeValueAsString(jobDefinition))
						.contentType(APPLICATION_JSON)
				).andExpect(status().isOk())
				.andExpect(jsonPath("$.id", notNullValue()));
	}
	
	@TestTemplate
	void shouldGetJob() throws Exception {
		final WriteJobDefinitionDto jobDefinition = Instancio.create(WriteJobDefinitionDto.class);
		
		// Account for async application configuration
		Thread.sleep(250);
		
		final MvcResult result = mvc.perform(post("/jobs")
				.content(objectMapper.writeValueAsString(jobDefinition))
				.contentType(APPLICATION_JSON)
		).andReturn();
		
		final byte[] expectedContent = result.getResponse().getContentAsByteArray();
		final ReadJobDefinitionDto contentDto = objectMapper.readValue(expectedContent, ReadJobDefinitionDto.class);
		
		final byte[] actualContent = mvc.perform(get("/jobs/" + contentDto.getId()))
				.andReturn().getResponse().getContentAsByteArray();
		
		assertArrayEquals(expectedContent, actualContent);
	}
	
	@TestTemplate
	void shouldGetJsonJob() throws Exception {
		final WriteJobDefinitionDto jobDefinition = Instancio.of(WriteJobDefinitionDto.class)
				.set(field(WriteScrapingConfigurationDto::getFormat), JSON)
				.set(field(WriteScrapingConfigurationDto::getItemSelector), "$")
				.set(field(WriteScrapingConfigurationDto::getDataPoints), List.of(
						Instancio.of(WriteJsonExtractionConfigurationDto.class)
								.set(field(WriteJsonExtractionConfigurationDto::getPath), "$.price")
								.set(field(WriteJsonExtractionConfigurationDto::getField), "price")
								.create()
				))
				.create();
		
		// Account for async application configuration
		Thread.sleep(250);
		
		final MvcResult result = mvc.perform(post("/jobs")
				.content(objectMapper.writeValueAsString(jobDefinition))
				.contentType(APPLICATION_JSON)
		).andExpect(status().isOk()).andReturn();
		
		final ReadJobDefinitionDto createdJob = objectMapper.readValue(result.getResponse().getContentAsByteArray(), ReadJobDefinitionDto.class);
		
		mvc.perform(get("/jobs/" + createdJob.getId()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.scraping.format", is("JSON")))
				.andExpect(jsonPath("$.scraping.itemSelector", is("$")))
				.andExpect(jsonPath("$.scraping.dataPoints[0].type", is("JSON")))
				.andExpect(jsonPath("$.scraping.dataPoints[0].path", is("$.price")))
				.andExpect(jsonPath("$.scraping.dataPoints[0].field", is("price")));
	}
	
	@TestTemplate
	void shouldGetDataPointsInOrderOfCreation() throws Exception {
		final WriteJobDefinitionDto jobDefinition = Instancio.of(WriteJobDefinitionDto.class)
				.set(field(WriteScrapingConfigurationDto::getDataPoints), List.of(
						Instancio.create(WriteTextExtractionConfigurationDto.class),
						Instancio.create(WriteTextExtractionConfigurationDto.class),
						Instancio.create(WriteTextExtractionConfigurationDto.class)
				))
				.create();
		
		// Account for async application configuration
		Thread.sleep(250);
		
		final MvcResult result = mvc.perform(post("/jobs")
				.content(objectMapper.writeValueAsString(jobDefinition))
				.contentType(APPLICATION_JSON)
		).andExpect(status().isOk()).andReturn();
		final JsonNode expectedJob = objectMapper.readTree(result.getResponse().getContentAsByteArray());
		
		// PostgreSQL moves an updated row, so without an explicit order it's returned last. Without table statistics the
		// query plan can happen to sort by id, which hides that.
		final long firstDataPointId = expectedJob.at("/scraping/dataPoints/0/id").asLong();
		jdbcTemplate.update("update extraction_definition set scraping_definition_id = scraping_definition_id where id = ?", firstDataPointId);
		jdbcTemplate.execute("analyze");
		
		final MvcResult actualResult = mvc.perform(get("/jobs/" + expectedJob.get("id").asLong()))
				.andExpect(status().isOk())
				.andReturn();
		
		assertEquals(expectedJob, objectMapper.readTree(actualResult.getResponse().getContentAsByteArray()));
	}
	
	@TestTemplate
	void shouldGetDescriptionListDataPointsInOrderOfCreation() throws Exception {
		final WriteJobDefinitionDto jobDefinition = Instancio.of(WriteJobDefinitionDto.class)
				.set(field(WriteScrapingConfigurationDto::getDataPoints), List.of(
						Instancio.of(WriteDescriptionListExtractionConfigurationDto.class)
								.set(field(WriteDescriptionListExtractionConfigurationDto::getDataPoints), List.of(
										Instancio.create(WriteDescriptionListExtractionDataPointConfigurationDto.class),
										Instancio.create(WriteDescriptionListExtractionDataPointConfigurationDto.class),
										Instancio.create(WriteDescriptionListExtractionDataPointConfigurationDto.class)
								))
								.create()
				))
				.create();
		
		// Account for async application configuration
		Thread.sleep(250);
		
		final MvcResult result = mvc.perform(post("/jobs")
				.content(objectMapper.writeValueAsString(jobDefinition))
				.contentType(APPLICATION_JSON)
		).andExpect(status().isOk()).andReturn();
		final JsonNode expectedJob = objectMapper.readTree(result.getResponse().getContentAsByteArray());
		
		// PostgreSQL moves an updated row, so without an explicit order it's returned last
		final long firstDataPointId = expectedJob.at("/scraping/dataPoints/0/dataPoints/0/id").asLong();
		jdbcTemplate.update("update description_list_extraction_data_point_definition set field = field where id = ?", firstDataPointId);
		
		final MvcResult actualResult = mvc.perform(get("/jobs/" + expectedJob.get("id").asLong()))
				.andExpect(status().isOk())
				.andReturn();
		
		assertEquals(expectedJob, objectMapper.readTree(actualResult.getResponse().getContentAsByteArray()));
	}
	
	@TestTemplate
	void shouldGetAllJobs() throws Exception {
		final WriteJobDefinitionDto jobDefinition = Instancio.create(WriteJobDefinitionDto.class);
		
		// Account for async application configuration
		Thread.sleep(250);
		
		final MvcResult result = mvc.perform(post("/jobs")
				.content(objectMapper.writeValueAsString(jobDefinition))
				.contentType(APPLICATION_JSON)
		).andReturn();
		
		final JsonNode expectedJob = objectMapper.readTree(result.getResponse().getContentAsByteArray());
		
		final MvcResult firstPageResult = mvc.perform(get("/jobs?page=0&size=1"))
				.andExpect(status().isOk())
				.andReturn();
		final int totalElements = objectMapper.readTree(firstPageResult.getResponse().getContentAsByteArray()).get("totalElements").asInt();
		
		// Jobs are sorted by id, so the job created last is on the last page
		final MvcResult lastPageResult = mvc.perform(get("/jobs?page=" + (totalElements - 1) + "&size=1"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content.length()").value(1))
				.andReturn();
		
		final JsonNode actualJob = objectMapper.readTree(lastPageResult.getResponse().getContentAsByteArray()).get("content").get(0);
		
		assertEquals(expectedJob, actualJob);
	}
	
	@TestTemplate
	void shouldGetJobReturn404() throws Exception {
		final long jobId = 99999999L;
		
		mvc.perform(get("/jobs/" + jobId))
				.andExpect(status().isNotFound());
	}
	
	@TestTemplate
	void shouldUpdateJob() throws Exception {
		final WriteJobDefinitionDto jobDefinition = Instancio.create(WriteJobDefinitionDto.class);
		
		// Account for async application configuration
		Thread.sleep(250);
		
		final MvcResult result = mvc.perform(post("/jobs")
				.content(objectMapper.writeValueAsString(jobDefinition))
				.contentType(APPLICATION_JSON)
		).andReturn();
		
		final byte[] expectedContent = result.getResponse().getContentAsByteArray();
		final ReadJobDefinitionDto contentDto = objectMapper.readValue(expectedContent, ReadJobDefinitionDto.class);
		
		mvc.perform(put("/jobs/" + contentDto.getId())
				.content(objectMapper.writeValueAsString(jobDefinition))
				.contentType(APPLICATION_JSON)
		).andExpect(status().isOk());
	}

	@TestTemplate
	void shouldReturnErrorResponseForInvalidJob() throws Exception {
		final WriteJobDefinitionDto jobDefinition = Instancio.of(WriteJobDefinitionDto.class)
				.set(field(BaseJobDefinitionDto::getName), "")
				.create();
		
		// Account for async application configuration
		Thread.sleep(250);
		
		mvc.perform(post("/jobs")
						.content(objectMapper.writeValueAsString(jobDefinition))
						.contentType(APPLICATION_JSON)
				).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status", is(400)))
				.andExpect(jsonPath("$.timestamp", isA(String.class)))
				.andExpect(jsonPath("$.errors", hasSize(1)))
				.andExpect(jsonPath("$.errors[0]", not(emptyString())));
	}
	
	@TestTemplate
	void shouldReturn400ForDuplicateJobName() throws Exception {
		final WriteJobDefinitionDto jobDefinition = Instancio.create(WriteJobDefinitionDto.class);
		
		// Account for async application configuration
		Thread.sleep(250);
		
		mvc.perform(post("/jobs")
				.content(objectMapper.writeValueAsString(jobDefinition))
				.contentType(APPLICATION_JSON)
		).andExpect(status().isOk());
		
		mvc.perform(post("/jobs")
						.content(objectMapper.writeValueAsString(jobDefinition))
						.contentType(APPLICATION_JSON)
				).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors", hasItem("Job name must be unique.")));
	}

	@TestTemplate
	void shouldReturn400ForConflictingFieldNames() throws Exception {
		final WriteJobDefinitionDto jobDefinition = Instancio.of(WriteJobDefinitionDto.class)
				.set(field(WriteScrapingConfigurationDto::getDataPoints), List.of(
						Instancio.of(WriteTextExtractionConfigurationDto.class)
								.set(field(WriteTextExtractionConfigurationDto::getField), "product")
								.create(),
						Instancio.of(WriteTextExtractionConfigurationDto.class)
								.set(field(WriteTextExtractionConfigurationDto::getField), "product.price")
								.create()
				))
				.create();

		// Account for async application configuration
		Thread.sleep(250);

		mvc.perform(post("/jobs")
						.content(objectMapper.writeValueAsString(jobDefinition))
						.contentType(APPLICATION_JSON)
				).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors", hasItem("Field name 'product' conflicts with nested field name 'product.price'.")));
	}
}
