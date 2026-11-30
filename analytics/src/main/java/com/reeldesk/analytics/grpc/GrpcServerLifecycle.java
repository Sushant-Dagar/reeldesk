package com.reeldesk.analytics.grpc;

import com.reeldesk.analytics.config.AnalyticsProperties;
import io.grpc.Server;
import io.grpc.health.v1.HealthCheckResponse.ServingStatus;
import io.grpc.netty.shaded.io.grpc.netty.NettyServerBuilder;
import io.grpc.protobuf.services.HealthStatusManager;
import io.grpc.protobuf.services.ProtoReflectionServiceV1;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.concurrent.TimeUnit;

/**
 * Runs the gRPC server alongside the Spring context. Exposes the standard grpc.health.v1 service
 * (used by Kubernetes gRPC probes) and server reflection (for grpcurl). On shutdown it marks itself
 * NOT_SERVING first, then drains in-flight calls for up to 10 s.
 */
@Component
public class GrpcServerLifecycle implements SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(GrpcServerLifecycle.class);

    private final WatchHistoryGrpcService service;
    private final int port;
    private final HealthStatusManager health = new HealthStatusManager();
    private volatile Server server;

    public GrpcServerLifecycle(WatchHistoryGrpcService service, AnalyticsProperties props) {
        this.service = service;
        this.port = props.grpcPort();
    }

    @Override
    public void start() {
        try {
            server = NettyServerBuilder.forPort(port)
                    .addService(service)
                    .addService(health.getHealthService())
                    .addService(ProtoReflectionServiceV1.newInstance())
                    .build()
                    .start();
        } catch (IOException e) {
            throw new UncheckedIOException("could not start gRPC server on port " + port, e);
        }
        health.setStatus("", ServingStatus.SERVING);
        log.info("gRPC server listening on port {}", server.getPort());
    }

    @Override
    public void stop() {
        if (server == null) return;
        health.enterTerminalState();
        server.shutdown();
        try {
            if (!server.awaitTermination(10, TimeUnit.SECONDS)) server.shutdownNow();
        } catch (InterruptedException e) {
            server.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public boolean isRunning() {
        return server != null && !server.isShutdown();
    }

    public int boundPort() {
        return server.getPort();
    }
}
