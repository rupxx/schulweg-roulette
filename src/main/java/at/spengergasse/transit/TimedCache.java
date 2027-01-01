package at.spengergasse.transit;

import java.time.Duration;
import java.time.Instant;
import java.util.function.Supplier;

/**
 * Keeps the last answer of a service for a while, and its last failure too. Without that, every visitor would wait for
 * the timeout again while a service hangs, one after the other. This way one of them waits and the rest know right away.
 */
class TimedCache<T> {

    private final Duration keepAnswer;
    private final Duration keepFailure;

    private T answer;
    private RuntimeException failure;
    private Instant validUntil = Instant.EPOCH;

    TimedCache(Duration keepAnswer, Duration keepFailure) {
        this.keepAnswer = keepAnswer;
        this.keepFailure = keepFailure;
    }

    /** The kept answer, or a new one from {@code service}. A failure is thrown, again and again until it's time to retry. */
    synchronized T get(Supplier<T> service) {
        return get(service, Instant.now());
    }

    synchronized T get(Supplier<T> service, Instant now) {
        if (!now.isBefore(validUntil)) {
            try {
                answer = service.get();
                failure = null;
                validUntil = now.plus(keepAnswer);
            } catch (RuntimeException e) {
                failure = e;
                validUntil = now.plus(keepFailure);
            }
        }
        if (failure != null) {
            throw failure;
        }
        return answer;
    }
}
