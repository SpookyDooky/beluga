package com.beluga.execution.service.worker;

import com.beluga.execution.event.task.task_result.TaskResultEvent;
import com.beluga.execution.model.task.ScrapingConfiguration;
import com.beluga.execution.model.task.Task;
import com.beluga.logging.ContextLogger;
import com.beluga.scraping.ScrapingService;
import com.beluga.scraping.model.ScrapingResult;
import com.beluga.util.TimingService;
import org.instancio.Instancio;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import static com.beluga.model.job_definition.configuration.scraping_configuration.ScrapingFormat.JSON;
import static org.instancio.Select.field;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WorkerTest {

	@Mock
	private ContextLogger logger;
	@Mock
	private ScrapingService scrapingService;
	@Mock
	private ApplicationEventPublisher applicationEventPublisher;
	@Mock
	private TimingService timingService;
	
	@InjectMocks
	private Worker worker;

	@Captor
	private ArgumentCaptor<TaskResultEvent> taskResultEventArgumentCaptor;

	@Test
	void shouldExecuteTask() {
		final Task task = Instancio.of(Task.class)
				.set(field(ScrapingConfiguration::isStoreSource), true)
				.create();

		final ScrapingResult scrapingResult = mock(RETURNS_DEEP_STUBS);
		when(scrapingService.scrape(task.getUrl(), task.getScrapingConfiguration())).thenReturn(scrapingResult);

		worker.execute(task);

		verify(applicationEventPublisher, times(2)).publishEvent(taskResultEventArgumentCaptor.capture());

		final TaskResultEvent taskResultEvent1 = taskResultEventArgumentCaptor.getAllValues().get(0);
		assertEquals("data.json", taskResultEvent1.getKey());
		assertEquals(scrapingResult.getResult(), taskResultEvent1.getPayload().getData());

		final TaskResultEvent taskResultEvent2 = taskResultEventArgumentCaptor.getAllValues().get(1);
		assertEquals("source.html", taskResultEvent2.getKey());
		assertEquals(scrapingResult.getRawPage(), taskResultEvent2.getPayload().getData());
	}

	@Test
	void shouldPublishSourceAsJsonWhenFormatIsJson() {
		final Task task = Instancio.of(Task.class)
				.set(field(ScrapingConfiguration::isStoreSource), true)
				.set(field(ScrapingConfiguration::getFormat), JSON)
				.create();

		final ScrapingResult scrapingResult = mock(RETURNS_DEEP_STUBS);
		when(scrapingService.scrape(task.getUrl(), task.getScrapingConfiguration())).thenReturn(scrapingResult);

		worker.execute(task);

		verify(applicationEventPublisher, times(2)).publishEvent(taskResultEventArgumentCaptor.capture());

		final TaskResultEvent taskResultEvent = taskResultEventArgumentCaptor.getAllValues().get(1);
		assertEquals("source.json", taskResultEvent.getKey());
		assertEquals(scrapingResult.getRawPage(), taskResultEvent.getPayload().getData());
	}

	@Test
	void shouldNotPublishSourceWhenStoreSourceIsDisabled() {
		final Task task = Instancio.of(Task.class)
				.set(field(ScrapingConfiguration::isStoreSource), false)
				.create();

		final ScrapingResult scrapingResult = mock(RETURNS_DEEP_STUBS);
		when(scrapingService.scrape(task.getUrl(), task.getScrapingConfiguration())).thenReturn(scrapingResult);

		worker.execute(task);

		verify(applicationEventPublisher).publishEvent(taskResultEventArgumentCaptor.capture());

		final TaskResultEvent taskResultEvent = taskResultEventArgumentCaptor.getValue();
		assertEquals("data.json", taskResultEvent.getKey());
		assertEquals(scrapingResult.getResult(), taskResultEvent.getPayload().getData());
	}
}