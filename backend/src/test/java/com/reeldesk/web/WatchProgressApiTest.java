package com.reeldesk.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.reeldesk.watch.PlaybackEvent;
import com.reeldesk.watch.PlaybackEventPublisher;
import com.reeldesk.watch.WatchHistoryClient;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Watch-progress endpoints through the real security chain and MySQL-mode H2; Kafka and the
 * analytics gRPC service are replaced at their interfaces.
 */
@SpringBootTest
@AutoConfigureMockMvc
@AutoConfigureObservability   // Boot turns metrics export off in tests unless asked
class WatchProgressApiTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @MockitoBean PlaybackEventPublisher publisher;
    @MockitoBean WatchHistoryClient history;

    private JsonNode body(MvcResult res) throws Exception {
        return json.readTree(res.getResponse().getContentAsString());
    }

    private String token(String email, String password) throws Exception {
        return body(mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password)))
                .andExpect(status().isOk()).andReturn()).get("token").asText();
    }

    /** Creates a published one-episode title through the admin API; returns the episode id. */
    private long publishedEpisode(String unique) throws Exception {
        String admin = "Bearer " + token("admin@reeldesk.test", "admin-password-123");
        long category = body(mvc.perform(post("/api/admin/categories").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Drama " + unique + "\"}"))
                .andExpect(status().isCreated()).andReturn()).get("id").asLong();
        long title = body(mvc.perform(post("/api/admin/titles").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"name":"Monsoon %s","type":"MOVIE","posterUrl":"https://img.example.com/m.jpg","categoryId":%d}
                                """.formatted(unique, category)))
                .andExpect(status().isCreated()).andReturn()).get("id").asLong();
        long episode = body(mvc.perform(post("/api/admin/titles/" + title + "/episodes").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"seasonNumber\":1,\"episodeNumber\":1,\"name\":\"Feature\",\"durationSeconds\":1800,\"streamPath\":\"m/master.m3u8\"}"))
                .andExpect(status().isCreated()).andReturn()).get("episodes").get(0).get("id").asLong();
        mvc.perform(post("/api/admin/titles/" + title + "/publish").header("Authorization", admin))
                .andExpect(status().isOk());
        return episode;
    }

    @Test
    void progressIsPublishedAndContinueWatchingIsJoinedWithCatalog() throws Exception {
        String unique = UUID.randomUUID().toString().substring(0, 8);
        long episodeId = publishedEpisode(unique);

        String email = "viewer-" + unique + "@reeldesk.test";
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"viewer-pass-1\",\"displayName\":\"V\"}".formatted(email)))
                .andExpect(status().isCreated());
        String viewer = "Bearer " + token(email, "viewer-pass-1");
        long userId = body(mvc.perform(get("/api/me").header("Authorization", viewer)).andReturn()).get("id").asLong();

        mvc.perform(post("/api/playback/episodes/" + episodeId + "/progress").header("Authorization", viewer)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"positionSeconds\":2000}"))
                .andExpect(status().isAccepted());

        ArgumentCaptor<PlaybackEvent> event = ArgumentCaptor.forClass(PlaybackEvent.class);
        verify(publisher).publish(event.capture());
        assertThat(event.getValue().userId()).isEqualTo(userId);
        assertThat(event.getValue().episodeId()).isEqualTo(episodeId);
        assertThat(event.getValue().positionSeconds()).isEqualTo(1800);  // clamped to the episode length

        when(history.continueWatching(eq(userId), anyInt())).thenReturn(new WatchHistoryClient.Result(
                List.of(new WatchHistoryClient.Progress(episodeId, 1, 450, 1800, Instant.now())), false));

        mvc.perform(get("/api/me/continue-watching").header("Authorization", viewer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.degraded").value(false))
                .andExpect(jsonPath("$.items[0].titleName").value("Monsoon " + unique))
                .andExpect(jsonPath("$.items[0].percentWatched").value(25));
    }

    @Test
    void progressValidationAndAuth() throws Exception {
        mvc.perform(post("/api/playback/episodes/1/progress").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"positionSeconds\":10}"))
                .andExpect(status().isUnauthorized());

        String admin = "Bearer " + token("admin@reeldesk.test", "admin-password-123");
        mvc.perform(post("/api/playback/episodes/1/progress").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"positionSeconds\":-5}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/playback/episodes/987654/progress").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"positionSeconds\":5}"))
                .andExpect(status().isNotFound());
        verifyNoInteractions(publisher);
    }

    @Test
    void degradedAnalyticsStillReturns200() throws Exception {
        when(history.continueWatching(anyLong(), anyInt())).thenReturn(WatchHistoryClient.Result.unavailable());
        String admin = "Bearer " + token("admin@reeldesk.test", "admin-password-123");

        mvc.perform(get("/api/me/continue-watching").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.degraded").value(true))
                .andExpect(jsonPath("$.items").isEmpty());
    }

    @Test
    void probesAndMetricsAreExposedForKubernetesAndPrometheus() throws Exception {
        mvc.perform(get("/actuator/health/liveness")).andExpect(status().isOk());
        mvc.perform(get("/actuator/health/readiness")).andExpect(status().isOk());
        mvc.perform(get("/actuator/prometheus"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("jvm_memory_used_bytes")));
    }
}
