package com.beluga.execution.service.worker.rate_limiting;

import com.google.common.util.concurrent.RateLimiter;
import com.google.common.util.concurrent.Uninterruptibles;

import java.time.Duration;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BooleanSupplier;

public class JitterRateLimiter {

    /**
     * This will lead to a much longer or shorter .acquire() time.
     */
    private static final double PROBABILITY_OF_EXTREME_VARIATION = 0.05;

    private static final long MAX_NEGATIVE_JITTER_MS = 2_000;
    private static final long MAX_POSITIVE_JITTER_MS = 5_000;

    private static final Duration PERMIT_CHECK_INTERVAL = Duration.ofSeconds(1);

    private final RateLimiter rateLimiter;

    private long minJitterMs;
    private long maxJitterMs;

    public JitterRateLimiter(final double rate) {
        this.rateLimiter = RateLimiter.create(rate);
        configureJitterRange(rate);
    }

    private void configureJitterRange(final double rate) {
        final double baseMs = 1.0 / rate * 1_000;

        minJitterMs = Math.min(MAX_NEGATIVE_JITTER_MS, (long) (0.3 * baseMs));
        maxJitterMs = Math.min(MAX_POSITIVE_JITTER_MS, (long) (0.7 * baseMs));
    }

    public void acquire() {
        acquire(() -> true);
    }

    /**
     * @param permitNeeded - serves as an early wait cut-off.
     * @return whether the acquisition succeeded, or false when the cut-off stopped the acquisition early.
     */
    public boolean acquire(final BooleanSupplier permitNeeded) {
        final long startNanos = System.nanoTime();

        if (!waitForPermit(permitNeeded)) {
            return false;
        }

        final long acquireMs = Duration.ofNanos(System.nanoTime() - startNanos).toMillis();

        if (hasJitterRange()) {
            final long jitterMs = ThreadLocalRandom.current().nextLong(minJitterMs, maxJitterMs);
            if (!sleepInSteps(jitterMs, permitNeeded)) {
                return false;
            }
        }

        if (ThreadLocalRandom.current().nextDouble() <= PROBABILITY_OF_EXTREME_VARIATION) {
            return sleepInSteps(acquireMs, permitNeeded);
        }

        return true;
    }

    /**
     * {@link RateLimiter#tryAcquire(Duration)} waits for a permit that comes within the step, and otherwise returns false
     * right away. Sleeping one step and trying again then waits until the permit is at most one step away.
     */
    private boolean waitForPermit(final BooleanSupplier permitNeeded) {
        while (!rateLimiter.tryAcquire(PERMIT_CHECK_INTERVAL)) {
            // Uninterruptible, like RateLimiter's own waits
            Uninterruptibles.sleepUninterruptibly(PERMIT_CHECK_INTERVAL);

            if (!permitNeeded.getAsBoolean()) {
                return false;
            }
        }

        return true;
    }

    private boolean sleepInSteps(final long ms,
                                 final BooleanSupplier permitNeeded) {
        long remainingMs = ms;
        while (remainingMs > 0) {
            final long stepMs = Math.min(remainingMs, PERMIT_CHECK_INTERVAL.toMillis());
            sleep(stepMs);
            remainingMs -= stepMs;

            if (remainingMs > 0 && !permitNeeded.getAsBoolean()) {
                return false;
            }
        }

        return true;
    }

    private boolean hasJitterRange() {
        return maxJitterMs > minJitterMs;
    }

    private void sleep(final long ms) {
        try {
            Thread.sleep(ms);
        } catch (final InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    public double getRate() {
        return rateLimiter.getRate();
    }
}
