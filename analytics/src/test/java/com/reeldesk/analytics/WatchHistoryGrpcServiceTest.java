package com.reeldesk.analytics;

import com.reeldesk.analytics.grpc.WatchHistoryGrpcService;
import com.reeldesk.analytics.history.TrendingTitle;
import com.reeldesk.analytics.history.WatchHistoryService;
import com.reeldesk.analytics.history.WatchProgressDocument;
import com.reeldesk.grpc.analytics.v1.*;
import io.grpc.ManagedChannel;
import io.grpc.Server;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.inprocess.InProcessChannelBuilder;
import io.grpc.inprocess.InProcessServerBuilder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

/** Exercises the gRPC contract (proto mapping, defaults, error status) over an in-process transport. */
class WatchHistoryGrpcServiceTest {

    WatchHistoryService history = mock(WatchHistoryService.class);
    Server server;
    ManagedChannel channel;
    WatchHistoryGrpc.WatchHistoryBlockingStub stub;

    @BeforeEach
    void start() throws Exception {
        String name = InProcessServerBuilder.generateName();
        server = InProcessServerBuilder.forName(name).directExecutor()
                .addService(new WatchHistoryGrpcService(history)).build().start();
        channel = InProcessChannelBuilder.forName(name).directExecutor().build();
        stub = WatchHistoryGrpc.newBlockingStub(channel);
    }

    @AfterEach
    void stop() {
        channel.shutdownNow();
        server.shutdownNow();
    }

    @Test
    void mapsContinueWatchingRowsAndDefaultsLimitToTen() {
        Instant at = Instant.parse("2026-11-30T10:00:00Z");
        when(history.continueWatching(7, 10)).thenReturn(List.of(
                new WatchProgressDocument("7:100", 7, 10, 100, 250, 1000, false, at, "e1")));

        ContinueWatchingResponse res = stub.getContinueWatching(
                ContinueWatchingRequest.newBuilder().setUserId(7).build());

        assertThat(res.getItemsList()).singleElement().satisfies(p -> {
            assertThat(p.getEpisodeId()).isEqualTo(100);
            assertThat(p.getTitleId()).isEqualTo(10);
            assertThat(p.getPositionSeconds()).isEqualTo(250);
            assertThat(p.getDurationSeconds()).isEqualTo(1000);
            assertThat(p.getUpdatedAtEpochMs()).isEqualTo(at.toEpochMilli());
        });
    }

    @Test
    void rejectsMissingUserIdWithInvalidArgument() {
        assertThatThrownBy(() -> stub.getContinueWatching(ContinueWatchingRequest.getDefaultInstance()))
                .isInstanceOfSatisfying(StatusRuntimeException.class,
                        e -> assertThat(e.getStatus().getCode()).isEqualTo(Status.Code.INVALID_ARGUMENT));
        verifyNoInteractions(history);
    }

    @Test
    void returnsTrendingTitles() {
        when(history.trending(7, 5)).thenReturn(List.of(new TrendingTitle(10, 42)));

        TrendingResponse res = stub.getTrending(TrendingRequest.newBuilder().setLimit(5).build());

        assertThat(res.getTitlesList()).singleElement().satisfies(t -> {
            assertThat(t.getTitleId()).isEqualTo(10);
            assertThat(t.getViewers()).isEqualTo(42);
        });
    }
}
