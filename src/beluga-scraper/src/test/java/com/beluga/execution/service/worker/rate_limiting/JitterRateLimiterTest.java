package com.beluga.execution.service.worker.rate_limiting;

import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.time.Duration;
import java.util.Random;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

class JitterRateLimiterTest {
	
	@Test
	void shouldJitterWithinBounds() {
		final double rate = 1.0;
		// No extreme variation, with real random jitter
		final ThreadLocalRandom random = mock(ThreadLocalRandom.class);
		when(random.nextDouble()).thenReturn(1.0);
		when(random.nextLong(300, 700)).thenAnswer(invocation -> new Random().nextLong(300, 700));

		try (final MockedStatic<ThreadLocalRandom> threadLocalRandom = mockStatic(ThreadLocalRandom.class)) {
			threadLocalRandom.when(ThreadLocalRandom::current).thenReturn(random);
			final JitterRateLimiter jitterRateLimiter = new JitterRateLimiter(rate);
			jitterRateLimiter.acquire();

			for (int i = 0; i < 10; i++) {
				final long startTime = System.currentTimeMillis();
				jitterRateLimiter.acquire();
				final long totalTime = System.currentTimeMillis() - startTime;

				assertTrue(totalTime >= 500);
				assertTrue(totalTime <= 2000);
			}
		}
	}

	@Test
	void shouldAcquire() {
		final JitterRateLimiter jitterRateLimiter = new JitterRateLimiter(1500.0);
		jitterRateLimiter.acquire();
	}

	@Test
	void shouldAcquireWhenPermitIsStillNeeded() {
		final JitterRateLimiter jitterRateLimiter = new JitterRateLimiter(1500.0);

		assertTrue(jitterRateLimiter.acquire(() -> true));
	}

	@Test
	void shouldStopWaitingForJitterWhenPermitIsNoLongerNeeded() {
		final JitterRateLimiter jitterRateLimiter = new JitterRateLimiter(0.01);

		final boolean acquired = assertTimeoutPreemptively(Duration.ofSeconds(3), () -> jitterRateLimiter.acquire(() -> false));

		assertFalse(acquired);
	}

	@Test
	void shouldStopWaitingForPermitWhenItIsNoLongerNeeded() {
		final JitterRateLimiter jitterRateLimiter = new JitterRateLimiter(0.01);
		jitterRateLimiter.acquire();

		final boolean acquired = assertTimeoutPreemptively(Duration.ofSeconds(3), () -> jitterRateLimiter.acquire(() -> false));

		assertFalse(acquired);
	}

	@Test
	void shouldWaitAsLongAsThePermitWaitAgainOnExtremeVariation() {
		final ThreadLocalRandom random = mock(ThreadLocalRandom.class);
		when(random.nextDouble()).thenReturn(0.0);
		when(random.nextLong(300, 700)).thenReturn(300L);

		try (final MockedStatic<ThreadLocalRandom> threadLocalRandom = mockStatic(ThreadLocalRandom.class)) {
			threadLocalRandom.when(ThreadLocalRandom::current).thenReturn(random);
			final JitterRateLimiter jitterRateLimiter = new JitterRateLimiter(1.0);
			jitterRateLimiter.acquire();

			final long startTime = System.currentTimeMillis();
			jitterRateLimiter.acquire();
			final long totalTime = System.currentTimeMillis() - startTime;

			// About 700 ms for the permit, 300 ms of jitter and 700 ms of extreme variation
			assertTrue(totalTime >= 1500);
		}
	}

	@Test
	void shouldStopWaitingForExtremeVariationWhenPermitIsNoLongerNeeded() {
		final ThreadLocalRandom random = mock(ThreadLocalRandom.class);
		when(random.nextDouble()).thenReturn(0.0);
		when(random.nextLong(750, 1750)).thenReturn(750L);

		try (final MockedStatic<ThreadLocalRandom> threadLocalRandom = mockStatic(ThreadLocalRandom.class)) {
			threadLocalRandom.when(ThreadLocalRandom::current).thenReturn(random);
			final JitterRateLimiter jitterRateLimiter = new JitterRateLimiter(0.4);
			jitterRateLimiter.acquire();

			// About 1750 ms for the permit, checked once, and 750 ms of jitter, not checked. The extreme variation
			// checks after its first second.
			final AtomicInteger checks = new AtomicInteger();
			final boolean acquired = jitterRateLimiter.acquire(() -> checks.incrementAndGet() == 1);

			assertFalse(acquired);
		}
	}
}
