package com.beluga.service.job;

import com.beluga.execution.model.task.TaskDefinition;
import com.beluga.execution.model.task.TaskStatus;
import com.beluga.logging.ContextLogger;
import com.beluga.model.job_definition.JobDefinition;
import com.beluga.model.job_definition.JobExecution;
import com.beluga.model.job_definition.JobStatus;
import com.beluga.persistence.repository.JobDefinitionRepository;
import com.beluga.service.exception.JobDefinitionNotFoundException;
import com.beluga.service.task.TaskDefinitionService;
import com.beluga.service.task.TaskExecutionService;
import jakarta.persistence.EntityNotFoundException;
import org.instancio.Instancio;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.net.URL;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static com.beluga.model.job_definition.JobStatus.ACTIVE;
import static com.beluga.model.job_definition.JobStatus.COMPLETED;
import static com.beluga.model.job_definition.JobStatus.PAUSED;
import static com.beluga.model.job_definition.JobStatus.PAUSING;
import static com.beluga.model.job_definition.JobStatus.PLANNED;
import static com.beluga.test_utils.TestReflectionUtility.assertAnnotationPresentOnMethod;
import static org.instancio.Select.field;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.params.provider.EnumSource.Mode.EXCLUDE;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class JobDefinitionServiceTest {

	@Mock
	private ContextLogger logger;
	@Mock
	private JobDefinitionRepository repository;
	@Mock
	private TaskDefinitionService taskDefinitionService;
	@Mock
	private TaskExecutionService taskExecutionService;
	@Mock
	private JobExecutionService jobExecutionService;

	@Captor
	private ArgumentCaptor<Pageable> pageableArgumentCaptor;
	
	@InjectMocks
	private JobDefinitionService jobDefinitionService;

	@Test
	void shouldSave() {
		final JobDefinition jobDefinition = mock();
		when(repository.save(jobDefinition)).thenReturn(jobDefinition);
		
		final JobDefinition result = jobDefinitionService.save(jobDefinition);
		
		assertSame(jobDefinition, result);
	}
	
	@Test
	void shouldHaveTransactionalAnnotationOnSave() {
		assertAnnotationPresentOnMethod(
				JobDefinitionService.class,
				Transactional.class,
				"save",
				JobDefinition.class
		);
	}
	

	@Test
	void shouldGetById() {
		final Long id = 123L;
		final JobDefinition jobDefinition = mock();
		when(repository.findById(id)).thenReturn(Optional.of(jobDefinition));
		
		final JobDefinition result = jobDefinitionService.getById(id);
		
		assertSame(jobDefinition, result);
	}
	
	@Test
	void shouldThrowEntityNotFoundExceptionForGetById() {
		final Long id = 123L;
		when(repository.findById(id)).thenReturn(Optional.empty());
		
		assertThrows(EntityNotFoundException.class, () -> jobDefinitionService.getById(id));
	}
	
	@Test
	void shouldHaveTransactionalAnnotationOnGetById() {
		assertAnnotationPresentOnMethod(
				JobDefinitionService.class,
				Transactional.class,
				"getById",
				Long.class
		);
	}
	
	@Test
	void shouldGetAndLockByIdForUpdate() {
		final Long id = 123L;
		final JobDefinition jobDefinition = mock();
		when(repository.findAndLockByIdForUpdate(id)).thenReturn(Optional.of(jobDefinition));
		
		final JobDefinition result = jobDefinitionService.getAndLockByIdForUpdate(id);
		
		assertSame(jobDefinition, result);
	}
	
	@Test
	void shouldThrowJobDefinitionNotFoundExceptionForGetAndLockByIdForUpdate() {
		final Long id = 123L;
		when(repository.findAndLockByIdForUpdate(id)).thenReturn(Optional.empty());
		
		assertThrows(JobDefinitionNotFoundException.class, () -> jobDefinitionService.getAndLockByIdForUpdate(id));
	}
	
	@Test
	void shouldHaveTransactionalAnnotationOnGetAndLockByIdForUpdate() {
		assertAnnotationPresentOnMethod(
				JobDefinitionService.class,
				Transactional.class,
				"getAndLockByIdForUpdate",
				Long.class
		);
	}
	
	@Test
	void shouldFindById() {
		final Long id = 123L;
		final Optional<JobDefinition> optional = Optional.empty();
		when(repository.findById(id)).thenReturn(optional);
		
		final Optional<JobDefinition> result = jobDefinitionService.findById(id);
		
		assertSame(optional, result);
	}
	
	@Test
	void shouldHaveTransactionalAnnotationOnFindById() {
		assertAnnotationPresentOnMethod(
				JobDefinitionService.class,
				Transactional.class,
				"findById",
				Long.class
		);
	}
	
	@Test
	void shouldSetTaskDefinitionsInactiveByUrl() {
		final Long jobId = 123L;
		final Set<URL> urls = Set.of(mock(URL.class));
		
		final JobDefinition jobDefinition = mock();
		when(repository.findById(jobId)).thenReturn(Optional.of(jobDefinition));
		
		jobDefinitionService.setTaskDefinitionsInactiveByUrl(jobId, urls);
		
		verify(jobDefinition).setTaskDefinitionsInactiveByUrl(urls);
		verify(repository).save(jobDefinition);
	}
	
	@Test
	void shouldActivatePlannedJobExecution() {
		final Long jobDefinitionId = 123L;
		final JobDefinition jobDefinition = mock();
		when(repository.findAndLockByIdForUpdate(jobDefinitionId)).thenReturn(Optional.of(jobDefinition));
		
		final JobExecution jobExecution = Instancio.of(JobExecution.class)
				.set(field(JobExecution::getStatus), PLANNED)
				.create();
		when(jobExecutionService.getByIdAndJobDefinitionId(jobExecution.getId(), jobDefinitionId)).thenReturn(jobExecution);
		
		jobDefinitionService.activateJobExecution(jobDefinitionId, jobExecution.getId());
		
		assertEquals(ACTIVE, jobExecution.getStatus());
		verify(jobExecutionService).save(jobExecution);
	}
	
	@ParameterizedTest
	@EnumSource(
			value = JobStatus.class,
			names = {
					"PLANNED"
			},
			mode = EXCLUDE
	)
	void shouldNotActivateJobExecutionThatIsNotPlanned(final JobStatus status) {
		final Long jobDefinitionId = 123L;
		final JobDefinition jobDefinition = mock();
		when(repository.findAndLockByIdForUpdate(jobDefinitionId)).thenReturn(Optional.of(jobDefinition));
		
		final JobExecution jobExecution = Instancio.of(JobExecution.class)
				.set(field(JobExecution::getStatus), status)
				.create();
		when(jobExecutionService.getByIdAndJobDefinitionId(jobExecution.getId(), jobDefinitionId)).thenReturn(jobExecution);
		
		jobDefinitionService.activateJobExecution(jobDefinitionId, jobExecution.getId());
		
		assertEquals(status, jobExecution.getStatus());
		verify(jobExecutionService, never()).save(any());
	}
	
	@Test
	void shouldCompleteActiveJobExecutionWhenItsRunFinishes() {
		final Long jobDefinitionId = 123L;
		final JobDefinition jobDefinition = mock();
		when(repository.findAndLockByIdForUpdate(jobDefinitionId)).thenReturn(Optional.of(jobDefinition));
		
		final JobExecution jobExecution = Instancio.of(JobExecution.class)
				.set(field(JobExecution::getStatus), ACTIVE)
				.create();
		when(jobExecutionService.getByIdAndJobDefinitionId(jobExecution.getId(), jobDefinitionId)).thenReturn(jobExecution);
		
		jobDefinitionService.finishJobExecutionRun(jobDefinitionId, jobExecution.getId());

		assertEquals(COMPLETED, jobExecution.getStatus());
		verify(jobExecutionService).save(jobExecution);
	}

	@Test
	void shouldPausePausingJobExecutionWithPausedTasksWhenItsRunFinishes() {
		final Long jobDefinitionId = 123L;
		final JobDefinition jobDefinition = mock();
		when(repository.findAndLockByIdForUpdate(jobDefinitionId)).thenReturn(Optional.of(jobDefinition));

		final JobExecution jobExecution = Instancio.of(JobExecution.class)
				.set(field(JobExecution::getStatus), PAUSING)
				.create();
		when(jobExecutionService.getByIdAndJobDefinitionId(jobExecution.getId(), jobDefinitionId)).thenReturn(jobExecution);
		when(taskExecutionService.hasTasksWithStatus(jobExecution.getId(), List.of(TaskStatus.PAUSED))).thenReturn(true);

		jobDefinitionService.finishJobExecutionRun(jobDefinitionId, jobExecution.getId());

		assertEquals(PAUSED, jobExecution.getStatus());
		verify(jobExecutionService).save(jobExecution);
	}

	@Test
	void shouldCompletePausingJobExecutionWithoutPausedTasksWhenItsRunFinishes() {
		final Long jobDefinitionId = 123L;
		final JobDefinition jobDefinition = mock();
		when(repository.findAndLockByIdForUpdate(jobDefinitionId)).thenReturn(Optional.of(jobDefinition));

		final JobExecution jobExecution = Instancio.of(JobExecution.class)
				.set(field(JobExecution::getStatus), PAUSING)
				.create();
		when(jobExecutionService.getByIdAndJobDefinitionId(jobExecution.getId(), jobDefinitionId)).thenReturn(jobExecution);
		when(taskExecutionService.hasTasksWithStatus(jobExecution.getId(), List.of(TaskStatus.PAUSED))).thenReturn(false);

		jobDefinitionService.finishJobExecutionRun(jobDefinitionId, jobExecution.getId());

		assertEquals(COMPLETED, jobExecution.getStatus());
		verify(jobExecutionService).save(jobExecution);
	}

	@ParameterizedTest
	@EnumSource(
			value = JobStatus.class,
			names = {
					"ACTIVE",
					"PAUSING"
			},
			mode = EXCLUDE
	)
	void shouldNotChangeJobExecutionThatIsNoLongerRunningWhenItsRunFinishes(final JobStatus status) {
		final Long jobDefinitionId = 123L;
		final JobDefinition jobDefinition = mock();
		when(repository.findAndLockByIdForUpdate(jobDefinitionId)).thenReturn(Optional.of(jobDefinition));

		final JobExecution jobExecution = Instancio.of(JobExecution.class)
				.set(field(JobExecution::getStatus), status)
				.create();
		when(jobExecutionService.getByIdAndJobDefinitionId(jobExecution.getId(), jobDefinitionId)).thenReturn(jobExecution);

		jobDefinitionService.finishJobExecutionRun(jobDefinitionId, jobExecution.getId());

		assertEquals(status, jobExecution.getStatus());
		verify(jobExecutionService, never()).save(any());
	}
	
	@Test
	void shouldAddTaskDefinitionsById() throws Exception {
		final Long jobDefinitionId = 123L;
		final JobDefinition jobDefinition = mock();
		when(repository.findById(jobDefinitionId)).thenReturn(Optional.of(jobDefinition));
		
		final URL existingUrl = URI.create("http://localhost:1234").toURL();
		final Set<String> existingUrls = Set.of(existingUrl.toExternalForm());
		when(taskDefinitionService.getActiveUrlsByJobDefinitionId(jobDefinitionId)).thenReturn(existingUrls);
		
		final URL newUrl = URI.create("http://localhost:12345").toURL();
		
		final TaskDefinition existingTask = Instancio.of(TaskDefinition.class)
				.set(field(TaskDefinition::getUrl), existingUrl)
				.create();
		final TaskDefinition newTask = Instancio.of(TaskDefinition.class)
				.set(field(TaskDefinition::getUrl), newUrl)
				.create();
		
		jobDefinitionService.addTaskDefinitionsById(
				List.of(existingTask, newTask),
				jobDefinitionId
		);
		
		verify(jobDefinition).addTaskDefinitions(List.of(newTask));
		verify(repository).save(jobDefinition);
	}

	@Test
	void shouldSkipDuplicateUrlsWhenAddingTaskDefinitionsById() throws Exception {
		final Long jobDefinitionId = 123L;
		final JobDefinition jobDefinition = mock();
		when(repository.findById(jobDefinitionId)).thenReturn(Optional.of(jobDefinition));
		when(taskDefinitionService.getActiveUrlsByJobDefinitionId(jobDefinitionId)).thenReturn(Set.of());

		final TaskDefinition firstTask = Instancio.of(TaskDefinition.class)
				.set(field(TaskDefinition::getUrl), URI.create("http://localhost:1234").toURL())
				.create();
		final TaskDefinition duplicateTask = Instancio.of(TaskDefinition.class)
				.set(field(TaskDefinition::getUrl), URI.create("http://localhost:1234").toURL())
				.create();

		jobDefinitionService.addTaskDefinitionsById(
				List.of(firstTask, duplicateTask),
				jobDefinitionId
		);

		verify(jobDefinition).addTaskDefinitions(List.of(firstTask));
	}

	@Test
	void shouldGetActiveTaskDefinitionsById() {
		final Long id = 123L;
		final List<TaskDefinition> expected = List.of();
		when(taskDefinitionService.getAllActiveByJobDefinitionId(id)).thenReturn(expected);
		
		final List<TaskDefinition> result = jobDefinitionService.getActiveTaskDefinitionsById(id);
		
		assertSame(expected, result);
	}

	@Test
	void shouldExistsByName() {
		final String name = "name";
		when(repository.existsByName(name)).thenReturn(true);

		assertTrue(jobDefinitionService.existsByName(name));
	}

	@Test
	void shouldDeleteByName() {
		final String name = "name";

		jobDefinitionService.deleteByName(name);

		verify(repository).deleteByName(name);
	}

	@Test
	void shouldGetNameById() {
		final JobDefinition jobDefinition = Instancio.create(JobDefinition.class);
		when(repository.findById(jobDefinition.getId())).thenReturn(Optional.of(jobDefinition));

		assertEquals(
				jobDefinition.getName(),
				jobDefinitionService.getNameById(jobDefinition.getId())
		);
	}

	@Test
	void shouldGetAllPaged() {
		final int page = 2;
		final int pageSize = 10;
		final Page<JobDefinition> jobDefinitionPage = mock();
		when(repository.findAll(pageableArgumentCaptor.capture())).thenReturn(jobDefinitionPage);

		final Page<JobDefinition> result = jobDefinitionService.getAllPaged(page, pageSize);

		assertSame(jobDefinitionPage, result);

		final Pageable pageable = pageableArgumentCaptor.getValue();
		assertEquals(page, pageable.getPageNumber());
		assertEquals(pageSize, pageable.getPageSize());
		assertEquals(Sort.by("id"), pageable.getSort());
	}

	@Test
	void shouldHaveTransactionalAnnotationOnGetAllPaged() {
		assertAnnotationPresentOnMethod(
				JobDefinitionService.class,
				Transactional.class,
				"getAllPaged",
				int.class,
				int.class
		);
	}
}