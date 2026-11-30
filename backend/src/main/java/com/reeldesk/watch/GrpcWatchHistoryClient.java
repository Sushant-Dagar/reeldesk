package com.reeldesk.watch;

import com.reeldesk.grpc.analytics.v1.ContinueWatchingRequest;
import com.reeldesk.grpc.analytics.v1.ContinueWatchingResponse;
import com.reeldesk.grpc.analytics.v1.WatchHistoryGrpc;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.retry.Retry;
import io.grpc.StatusRuntimeException;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * Calls the analytics service with a hard deadline, a retry for transient errors and a circuit
 * breaker around both. When analytics is slow or down the home page still renders: the caller
 * gets an empty, {@code degraded} result instead of an error, and once the breaker opens we stop
 * spending the deadline on every request.
 */
public class GrpcWatchHistoryClient implements WatchHistoryClient {

    private static final Logger log = LoggerFactory.getLogger(GrpcWatchHistoryClient.class);

    private final WatchHistoryGrpc.WatchHistoryBlockingStub stub;
    private final Duration deadline;
    private final CircuitBreaker breaker;
    private final Retry retry;
    private final Counter fallbacks;

    public GrpcWatchHistoryClient(WatchHistoryGrpc.WatchHistoryBlockingStub stub, Duration deadline,
                                  CircuitBreaker breaker, Retry retry, MeterRegistry meters) {
        this.stub = stub;
        this.deadline = deadline;
        this.breaker = breaker;
        this.retry = retry;
        this.fallbacks = meters.counter("reeldesk.analytics.fallbacks");
    }

    @Override
    public Result continueWatching(long userId, int limit) {
        Supplier<ContinueWatchingResponse> call = () -> stub
                .withDeadlineAfter(deadline.toMillis(), TimeUnit.MILLISECONDS)
                .getContinueWatching(ContinueWatchingRequest.newBuilder().setUserId(userId).setLimit(limit).build());
        // retry sits outside the breaker: every attempt is recorded, and an open breaker stops retries at once
        Supplier<ContinueWatchingResponse> guarded =
                Retry.decorateSupplier(retry, CircuitBreaker.decorateSupplier(breaker, call));
        try {
            ContinueWatchingResponse response = guarded.get();
            return new Result(response.getItemsList().stream()
                    .map(p -> new Progress(p.getEpisodeId(), p.getTitleId(), p.getPositionSeconds(),
                            p.getDurationSeconds(), Instant.ofEpochMilli(p.getUpdatedAtEpochMs())))
                    .toList(), false);
        } catch (CallNotPermittedException open) {
            fallbacks.increment();
            return Result.unavailable();
        } catch (StatusRuntimeException e) {
            fallbacks.increment();
            log.warn("analytics continue-watching failed: {}", e.getStatus());
            return Result.unavailable();
        }
    }
}
