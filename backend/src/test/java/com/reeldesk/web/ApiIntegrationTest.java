package com.reeldesk.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;

import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** End-to-end through the real security chain, Flyway schema and JPA, on H2 in MySQL mode. */
@SpringBootTest
@AutoConfigureMockMvc
class ApiIntegrationTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    private String login(String email, String password) throws Exception {
        MvcResult res = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password)))
                .andExpect(status().isOk())
                .andReturn();
        return json.readTree(res.getResponse().getContentAsString()).get("token").asText();
    }

    private String adminToken() throws Exception {
        return login("admin@reeldesk.test", "admin-password-123");
    }

    private String viewerToken() throws Exception {
        String email = "viewer-" + UUID.randomUUID() + "@reeldesk.test";
        MvcResult res = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"viewer-pass-1\",\"displayName\":\"Viewer\"}".formatted(email)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.role").value("VIEWER"))
                .andReturn();
        return json.readTree(res.getResponse().getContentAsString()).get("token").asText();
    }

    private JsonNode body(MvcResult res) throws Exception {
        return json.readTree(res.getResponse().getContentAsString());
    }

    @Test
    void wrongPasswordGets401ProblemJson() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"admin@reeldesk.test\",\"password\":\"nope\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Invalid email or password"));
    }

    @Test
    void invalidRegistrationReturnsFieldErrors() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"not-an-email\",\"password\":\"short\",\"displayName\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.email").exists())
                .andExpect(jsonPath("$.fields.password").exists())
                .andExpect(jsonPath("$.fields.displayName").exists());
    }

    @Test
    void adminRoutesRequireStaffRole() throws Exception {
        mvc.perform(get("/api/admin/dashboard")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/dashboard").header("Authorization", "Bearer " + viewerToken()))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/dashboard").header("Authorization", "Bearer " + adminToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.users").value(greaterThanOrEqualTo(1)));
        mvc.perform(get("/api/admin/dashboard").header("Authorization", "Bearer garbage.token.value"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void fullPublishingFlow() throws Exception {
        String admin = "Bearer " + adminToken();
        String unique = UUID.randomUUID().toString().substring(0, 8);

        JsonNode category = body(mvc.perform(post("/api/admin/categories").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Thriller " + unique + "\"}"))
                .andExpect(status().isCreated()).andReturn());

        JsonNode title = body(mvc.perform(post("/api/admin/titles").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Night Shift %s","type":"SERIES","releaseYear":2025,"maturityRating":"U/A 16+",
                                 "posterUrl":"https://img.example.com/ns.jpg","categoryId":%d}
                                """.formatted(unique, category.get("id").asLong())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andReturn());
        long id = title.get("id").asLong();
        String slug = title.get("slug").asText();

        // Draft is invisible to the public catalog
        mvc.perform(get("/api/public/titles/" + slug)).andExpect(status().isNotFound());

        // Publishing without an episode breaks a business rule
        mvc.perform(post("/api/admin/titles/" + id + "/publish").header("Authorization", admin))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.violations", hasItem("at least one episode is required")));

        JsonNode withEpisode = body(mvc.perform(post("/api/admin/titles/" + id + "/episodes").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"seasonNumber\":1,\"episodeNumber\":1,\"name\":\"Pilot\",\"durationSeconds\":1800,\"streamPath\":\"ns/s1e1/master.m3u8\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.episodes", hasSize(1)))
                .andReturn());
        long episodeId = withEpisode.get("episodes").get(0).get("id").asLong();

        mvc.perform(post("/api/admin/titles/" + id + "/publish").header("Authorization", admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"));

        mvc.perform(get("/api/public/titles").param("q", "night shift " + unique))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].categoryName").value("Thriller " + unique));

        // Playback needs a login and returns a signed, expiring manifest URL
        mvc.perform(get("/api/playback/episodes/" + episodeId)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/playback/episodes/" + episodeId).header("Authorization", "Bearer " + viewerToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.manifestUrl", startsWith("https://cdn.example.com/ns/s1e1/master.m3u8?exp=")))
                .andExpect(jsonPath("$.manifestUrl", containsString("&sig=")));
    }

    @Test
    void staleUpdateIsRejectedWith409() throws Exception {
        String admin = "Bearer " + adminToken();
        JsonNode created = body(mvc.perform(post("/api/admin/titles").header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Versioned\",\"type\":\"MOVIE\"}"))
                .andExpect(status().isCreated()).andReturn());
        long id = created.get("id").asLong();

        mvc.perform(put("/api/admin/titles/" + id).header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Versioned v2\",\"type\":\"MOVIE\",\"version\":0}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(1));

        mvc.perform(put("/api/admin/titles/" + id).header("Authorization", admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Versioned v3\",\"type\":\"MOVIE\",\"version\":0}"))
                .andExpect(status().isConflict());
    }

    @Test
    void onlyAdminsCanDelete() throws Exception {
        mvc.perform(delete("/api/admin/titles/999999").header("Authorization", "Bearer " + viewerToken()))
                .andExpect(status().isForbidden());
        mvc.perform(delete("/api/admin/titles/999999").header("Authorization", "Bearer " + adminToken()))
                .andExpect(status().isNotFound());
    }
}
