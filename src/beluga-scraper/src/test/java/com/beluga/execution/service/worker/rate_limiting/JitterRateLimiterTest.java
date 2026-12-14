package com.beluga.execution.service.worker.rate_limiting;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JitterRateLimiterTest {
	
	@Test
	void shouldJitterWithinBounds() {
		final double rate = 1.0;
		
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
}