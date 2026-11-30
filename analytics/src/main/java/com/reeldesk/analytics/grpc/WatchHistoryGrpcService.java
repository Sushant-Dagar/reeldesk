package com.reeldesk.analytics.grpc;

import com.reeldesk.analytics.history.WatchHistoryService;
import com.reeldesk.grpc.analytics.v1.*;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import org.springframework.stereotype.Component;

@Component
public class WatchHistoryGrpcService extends WatchHistoryGrpc.WatchHistoryImplBase {

    private final WatchHistoryService history;

    public WatchHistoryGrpcService(WatchHistoryService history) {
        this.history = history;
    }

    @Override
    public void getContinueWatching(ContinueWatchingRequest request, StreamObserver<ContinueWatchingResponse> out) {
        if (request.getUserId() <= 0) {
            out.onError(Status.INVALID_ARGUMENT.withDescription("user_id must be positive").asRuntimeException());
            return;
        }
        int limit = request.getLimit() == 0 ? 10 : request.getLimit();
        ContinueWatchingResponse.Builder response = ContinueWatchingResponse.newBuilder();
        history.continueWatching(request.getUserId(), limit).forEach(d -> response.addItems(WatchProgress.newBuilder()
                .setEpisodeId(d.episodeId())
                .setTitleId(d.titleId())
                .setPositionSeconds(d.positionSeconds())
                .setDurationSeconds(d.durationSeconds())
                .setUpdatedAtEpochMs(d.updatedAt().toEpochMilli())));
        out.onNext(response.build());
        out.onCompleted();
    }

    @Override
    public void getTrending(TrendingRequest request, StreamObserver<TrendingResponse> out) {
        int days = request.getDays() == 0 ? 7 : request.getDays();
        int limit = request.getLimit() == 0 ? 10 : request.getLimit();
        TrendingResponse.Builder response = TrendingResponse.newBuilder();
        history.trending(days, limit).forEach(t -> response.addTitles(
                com.reeldesk.grpc.analytics.v1.TrendingTitle.newBuilder()
                        .setTitleId(t.titleId()).setViewers(t.viewers())));
        out.onNext(response.build());
        out.onCompleted();
    }
}
