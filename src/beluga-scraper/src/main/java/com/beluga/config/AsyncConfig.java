package com.beluga.config;

import com.beluga.async.CustomAsyncTaskExecutor;
import org.slf4j.MDC;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;

/**
 * Runs {@link Async} methods on a {@link CustomAsyncTaskExecutor}, which clears the {@link MDC} for each task.
 */
@Configuration
@EnableAsync
public class AsyncConfig {
	
	@Bean
	public Executor taskExecutor() {
		final ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();

		executor.setCorePoolSize(256);
		executor.setQueueCapacity(0);
		executor.setThreadNamePrefix("async-executor-");
		executor.initialize();
		
		return new CustomAsyncTaskExecutor(executor);
	}
}
