package com.beluga.config;

import com.beluga.async.CustomAsyncTaskExecutor;
import org.slf4j.MDC;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.SimpleAsyncTaskExecutor;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.EnableAsync;

import java.util.concurrent.Executor;

/**
 * Runs {@link Async} methods on a {@link CustomAsyncTaskExecutor}, which clears the {@link MDC} for each task.
 */
@Configuration
@EnableAsync
public class AsyncConfig {
	
	@Bean
	public Executor taskExecutor() {
		final SimpleAsyncTaskExecutor executor = new SimpleAsyncTaskExecutor();

		executor.setThreadNamePrefix("async-executor-");
		executor.setVirtualThreads(true);
		
		return new CustomAsyncTaskExecutor(executor);
	}
}
