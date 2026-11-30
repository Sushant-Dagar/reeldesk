package com.reeldesk.watch;

import com.reeldesk.grpc.analytics.v1.ContinueWatchingRequest;
import com.reeldesk.grpc.analytics.v1.ContinueWatchingResponse;
import com.reeldesk.grpc.analytics.v1.WatchHistoryGrpc;
import com.reeldesk.grpc.analytics.v1.WatchProgress;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;
import io.grpc.ManagedChannel;
import io.grpc.Server;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import io.grpc.stub.StreamObserver;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/** Real gRPC stack (in-process transport) against a fake analytics server we can make fail on demand. */
class GrpcWatchHistoryClientTest {

    final AtomicInteger calls = new AtomicInteger();
    final AtomicBoolean down = new AtomicBoolean();
    final SimpleMeterRegistry meters = new SimpleMeterRegistry();
    Server server;
    ManagedChannel channel;
    CircuitBreaker breaker;
    GrpcWatchHistoryClient client;

    class FakeAnalytics extends WatchHistoryGrpc.WatchHistoryImplBase {
        @Override
        public void getContinueWatching(ContinueWatchingRequest req, StreamObserver<ContinueWatchingResponse> out) {
            calls.incrementAndGet();
            if (down.get()) {
                out.onError(Status.UNAVAILABLE.withDescription("analytics restarting").asRuntimeException());
                return;
            }
            out.onNext(ContinueWatchingResponse.newBuilder().addItems(WatchProgress.newBuilder()
                    .setEpisodeId(100).setTitleId(10).setPositionSeconds(600).setDurationSeconds(1800)
                    .setUpdatedAtEpochMs(1_700_000_000_000L)).build());
            out.onCompleted();
        }
    }

    @BeforeEach
    void start() throws Exception {
        String name = InProcessServerBuilder.generateName();
        server = InProcessServerBuilder.forName(name).directExecutor().addService(new FakeAnalytics()).build().start();
        channel = InProcessChannelBuilder.forName(name).directExecutor().build();
        breaker = CircuitBreaker.of("analytics", CircuitBreakerConfig.custom()
                .slidingWindowSize(4).minimumNumberOfCalls(4).failureRateThreshold(50)
                .waitDurationInOpenState(Duration.ofMinutes(1))
                .recordExceptions(StatusRuntimeException.class).build());
        Retry retry = Retry.of("analytics", RetryConfig.custom().maxAttempts(2).waitDuration(Duration.ofMillis(1))
                .retryExceptions(StatusRuntimeException.class).build());
        client = new GrpcWatchHistoryClient(WatchHistoryGrpc.newBlockingStub(channel), Duration.ofMillis(500),
                breaker, retry, meters);
    }

    @AfterEach
    void stop() {
        channel.shutdownNow();
        server.shutdownNow();
    }

    @Test
    void mapsResponse() {
        WatchHistoryClient.Result result = client.continueWatching(7, 10);

        assertThat(result.degraded()).isFalse();
        assertThat(result.items()).singleElement().satisfies(p -> {
            assertThat(p.episodeId()).isEqualTo(100);
            assertThat(p.positionSeconds()).isEqualTo(600);
            assertThat(p.updatedAt().toEpochMilli()).isEqualTo(1_700_000_000_000L);
        });
    }

    @Test
    void transientFailureIsRetriedThenDegradesInsteadOfThrowing() {
        down.set(true);

        WatchHistoryClient.Result result = client.continueWatching(7, 10);

        assertThat(result.degraded()).isTrue();
        assertThat(result.items()).isEmpty();
        assertThat(calls.get()).isEqualTo(2);  // first try + one retry
        assertThat(meters.counter("reeldesk.analytics.fallbacks").count()).isEqualTo(1.0);
    }

    @Test
    void breakerOpensAndStopsCallingAnUnhealthyService() {
        down.set(true);
        client.continueWatching(7, 10);
        client.continueWatching(7, 10);  // 4 failed attempts recorded -> breaker opens
        assertThat(breaker.getState()).isEqualTo(CircuitBreaker.State.OPEN);

        int before = calls.get();
        WatchHistoryClient.Result result = client.continueWatching(7, 10);

        assertThat(result.degraded()).isTrue();
        assertThat(calls.get()).isEqualTo(before);  // short-circuited, no network call made
    }
}
