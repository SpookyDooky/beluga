package com.beluga.model.job_definition;

import com.beluga.execution.model.task.TaskExecution;
import com.beluga.model.job_definition.exception.InvalidJobStatusTransitionException;
import org.instancio.Instancio;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.List;
import java.util.stream.Stream;

import static com.beluga.execution.model.task.TaskStatus.*;
import static org.instancio.Select.field;
import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.params.provider.EnumSource.Mode.EXCLUDE;
import static org.junit.jupiter.params.provider.EnumSource.Mode.INCLUDE;

class JobExecutionTest {

    @Test
    void shouldAddTask() {
        final JobExecution jobExecution = new JobExecution();
        final TaskExecution taskExecution = Instancio.create(TaskExecution.class);

        jobExecution.addTask(taskExecution);

        assertSame(jobExecution, taskExecution.getJobExecution());
        assertEquals(1, jobExecution.getTasks().size());
        assertTrue(jobExecution.getTasks().contains(taskExecution));
    }

    @Test
    void shouldGetTasksByStatus() {
        final TaskExecution completedTask = Instancio.of(TaskExecution.class)
                .set(field(TaskExecution::getStatus), COMPLETED)
                .create();
        final TaskExecution pausedTask = Instancio.of(TaskExecution.class)
                .set(field(TaskExecution::getStatus), PAUSED)
                .create();

        final JobExecution jobExecution = Instancio.of(JobExecution.class)
                .set(field(JobExecution::getTasks), List.of(
                        completedTask,
                        pausedTask
                )).create();

        final List<TaskExecution> result = jobExecution.getTasksByStatus(PAUSED);

        assertEquals(1, result.size());
        assertTrue(result.contains(pausedTask));
    }

    @ParameterizedTest
    @MethodSource
    void shouldTransitionTo(final JobStatus currentStatus,
                            final JobStatus requestedStatus) {
        final JobExecution jobExecution = Instancio.of(JobExecution.class)
                .set(field(JobExecution::getStatus), currentStatus)
                .create();

        jobExecution.transitionTo(requestedStatus);

        assertEquals(requestedStatus, jobExecution.getStatus());
    }

    static Stream<Arguments> shouldTransitionTo() {
        return Stream.of(
                Arguments.of(JobStatus.PLANNED, JobStatus.ACTIVE),
                Arguments.of(JobStatus.PLANNED, JobStatus.PAUSING),
                Arguments.of(JobStatus.PLANNED, JobStatus.STOPPED),
                Arguments.of(JobStatus.ACTIVE, JobStatus.PAUSING),
                Arguments.of(JobStatus.ACTIVE, JobStatus.STOPPED),
                Arguments.of(JobStatus.ACTIVE, JobStatus.COMPLETED),
                Arguments.of(JobStatus.PAUSING, JobStatus.PAUSED),
                Arguments.of(JobStatus.PAUSING, JobStatus.STOPPED),
                Arguments.of(JobStatus.PAUSING, JobStatus.COMPLETED),
                Arguments.of(JobStatus.PAUSED, JobStatus.ACTIVE),
                Arguments.of(JobStatus.PAUSED, JobStatus.STOPPED)
        );
    }

    @ParameterizedTest
    @MethodSource
    void shouldNotTransitionTo(final JobStatus currentStatus,
                               final JobStatus requestedStatus) {
        final JobExecution jobExecution = Instancio.of(JobExecution.class)
                .set(field(JobExecution::getStatus), currentStatus)
                .create();

        final InvalidJobStatusTransitionException exception = assertThrows(
                InvalidJobStatusTransitionException.class,
                () -> jobExecution.transitionTo(requestedStatus)
        );

        assertEquals(
                "Execution " + jobExecution.getId() + " is " + currentStatus + " and can't be changed to " + requestedStatus + ".",
                exception.getMessage()
        );
        assertEquals(currentStatus, jobExecution.getStatus());
    }

    static Stream<Arguments> shouldNotTransitionTo() {
        return Stream.of(
                Arguments.of(JobStatus.PLANNED, JobStatus.PLANNED),
                Arguments.of(JobStatus.PLANNED, JobStatus.PAUSED),
                Arguments.of(JobStatus.PLANNED, JobStatus.COMPLETED),
                Arguments.of(JobStatus.ACTIVE, JobStatus.PLANNED),
                Arguments.of(JobStatus.ACTIVE, JobStatus.ACTIVE),
                Arguments.of(JobStatus.ACTIVE, JobStatus.PAUSED),
                Arguments.of(JobStatus.PAUSING, JobStatus.PLANNED),
                Arguments.of(JobStatus.PAUSING, JobStatus.ACTIVE),
                Arguments.of(JobStatus.PAUSING, JobStatus.PAUSING),
                Arguments.of(JobStatus.PAUSED, JobStatus.PLANNED),
                Arguments.of(JobStatus.PAUSED, JobStatus.PAUSING),
                Arguments.of(JobStatus.PAUSED, JobStatus.PAUSED),
                Arguments.of(JobStatus.PAUSED, JobStatus.COMPLETED),
                Arguments.of(JobStatus.STOPPED, JobStatus.PLANNED),
                Arguments.of(JobStatus.STOPPED, JobStatus.ACTIVE),
                Arguments.of(JobStatus.STOPPED, JobStatus.PAUSING),
                Arguments.of(JobStatus.STOPPED, JobStatus.PAUSED),
                Arguments.of(JobStatus.STOPPED, JobStatus.STOPPED),
                Arguments.of(JobStatus.STOPPED, JobStatus.COMPLETED),
                Arguments.of(JobStatus.COMPLETED, JobStatus.PLANNED),
                Arguments.of(JobStatus.COMPLETED, JobStatus.ACTIVE),
                Arguments.of(JobStatus.COMPLETED, JobStatus.PAUSING),
                Arguments.of(JobStatus.COMPLETED, JobStatus.PAUSED),
                Arguments.of(JobStatus.COMPLETED, JobStatus.STOPPED),
                Arguments.of(JobStatus.COMPLETED, JobStatus.COMPLETED)
        );
    }

    @ParameterizedTest
    @EnumSource(
            value = JobStatus.class,
            names = {
                    "PLANNED",
                    "ACTIVE",
                    "PAUSING",
                    "PAUSED"
            }
    )
    void shouldBeRunning(final JobStatus status) {
        final JobExecution jobExecution = Instancio.of(JobExecution.class)
                .set(field(JobExecution::getStatus), status)
                .create();

        assertTrue(jobExecution.isRunning());
    }

    @ParameterizedTest
    @EnumSource(
			value = JobStatus.class,
			names = {
					"PLANNED",
					"ACTIVE",
					"PAUSING",
					"PAUSED"
			},
			mode = EXCLUDE
	)
    void shouldNotBeRunning(final JobStatus status) {
        final JobExecution jobExecution = Instancio.of(JobExecution.class)
                .set(field(JobExecution::getStatus), status)
                .create();

        assertFalse(jobExecution.isRunning());
    }

	@ParameterizedTest
	@EnumSource(
			value = JobStatus.class,
			names = {
					"PAUSING"
			},
			mode = INCLUDE
	)
	void shouldBePausing(final JobStatus status) {
		final JobExecution jobExecution = Instancio.of(JobExecution.class)
				.set(field(JobExecution::getStatus), status)
				.create();

		assertTrue(jobExecution.isPausing());
	}

	@ParameterizedTest
	@EnumSource(
			value = JobStatus.class,
			names = {
					"PAUSING"
			},
			mode = EXCLUDE
	)
	void shouldNotBePausing(final JobStatus status) {
		final JobExecution jobExecution = Instancio.of(JobExecution.class)
				.set(field(JobExecution::getStatus), status)
				.create();

		assertFalse(jobExecution.isPausing());
	}

	@ParameterizedTest
	@EnumSource(
			value = JobStatus.class,
			names = {
					"PAUSED"
			},
			mode = INCLUDE
	)
	void shouldBePaused(final JobStatus status) {
		final JobExecution jobExecution = Instancio.of(JobExecution.class)
				.set(field(JobExecution::getStatus), status)
				.create();

		assertTrue(jobExecution.isPaused());
	}

	@ParameterizedTest
	@EnumSource(
			value = JobStatus.class,
			names = {
					"PAUSED"
			},
			mode = EXCLUDE
	)
	void shouldNotBePaused(final JobStatus status) {
		final JobExecution jobExecution = Instancio.of(JobExecution.class)
				.set(field(JobExecution::getStatus), status)
				.create();

		assertFalse(jobExecution.isPaused());
	}

    @ParameterizedTest
    @EnumSource(
            value = JobStatus.class,
            names = {
                    "PLANNED"
            },
            mode = INCLUDE
    )
    void shouldBePlanned(final JobStatus status) {
        final JobExecution jobExecution = Instancio.of(JobExecution.class)
                .set(field(JobExecution::getStatus), status)
                .create();

        assertTrue(jobExecution.isPlanned());
    }

    @ParameterizedTest
    @EnumSource(
            value = JobStatus.class,
            names = {
                    "PLANNED"
            },
            mode = EXCLUDE
    )
    void shouldNotBePlanned(final JobStatus status) {
        final JobExecution jobExecution = Instancio.of(JobExecution.class)
                .set(field(JobExecution::getStatus), status)
                .create();

        assertFalse(jobExecution.isPlanned());
    }

    @ParameterizedTest
    @EnumSource(
            value = JobStatus.class,
            names = {
                    "ACTIVE"
            },
            mode = INCLUDE
    )
    void shouldBeActive(final JobStatus status) {
        final JobExecution jobExecution = Instancio.of(JobExecution.class)
                .set(field(JobExecution::getStatus), status)
                .create();

        assertTrue(jobExecution.isActive());
    }

    @ParameterizedTest
    @EnumSource(
            value = JobStatus.class,
            names = {
                    "ACTIVE"
            },
            mode = EXCLUDE
    )
    void shouldNotBeActive(final JobStatus status) {
        final JobExecution jobExecution = Instancio.of(JobExecution.class)
                .set(field(JobExecution::getStatus), status)
                .create();

        assertFalse(jobExecution.isActive());
    }
}
