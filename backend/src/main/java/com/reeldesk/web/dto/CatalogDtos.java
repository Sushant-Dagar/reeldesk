package com.reeldesk.web.dto;

import com.reeldesk.domain.TitleStatus;
import com.reeldesk.domain.TitleType;
import jakarta.validation.constraints.*;
import org.springframework.data.domain.Page;

import java.time.Instant;
import java.util.List;
import java.util.function.Function;

public final class CatalogDtos {

    private CatalogDtos() {
    }

    public record CategoryView(Long id, String name, String slug) {
    }

    public record CategoryRequest(@NotBlank @Size(max = 80) String name) {
    }

    public record TitleSummary(Long id, String slug, String name, TitleType type, TitleStatus status,
                               Integer releaseYear, String maturityRating, String posterUrl, String categoryName) {
    }

    public record EpisodeView(Long id, int seasonNumber, int episodeNumber, String name, int durationSeconds) {
    }

    public record TitleDetail(Long id, String slug, String name, String description, TitleType type,
                              TitleStatus status, Integer releaseYear, String maturityRating, String posterUrl,
                              CategoryView category, List<EpisodeView> episodes, long version,
                              Instant publishedAt, Instant updatedAt) {
    }

    public record TitleRequest(
            @NotBlank @Size(max = 160) String name,
            @Size(max = 5000) String description,
            @NotNull TitleType type,
            @Min(1900) @Max(2100) Integer releaseYear,
            @Pattern(regexp = "U|U/A 7\\+|U/A 13\\+|U/A 16\\+|A", message = "must be a CBFC/OTT rating: U, U/A 7+, U/A 13+, U/A 16+ or A")
            String maturityRating,
            @Size(max = 500) @Pattern(regexp = "^https?://.*", message = "must be an http(s) URL") String posterUrl,
            Long categoryId,
            /** Required on update: the version the client last read, for optimistic locking. */
            Long version) {
    }

    public record EpisodeRequest(
            @Min(1) @Max(100) int seasonNumber,
            @Min(1) @Max(1000) int episodeNumber,
            @NotBlank @Size(max = 160) String name,
            @Min(1) @Max(36000) int durationSeconds,
            @NotBlank @Size(max = 500) @Pattern(regexp = "^[A-Za-z0-9_./-]+\\.m3u8$", message = "must be a relative path to an .m3u8 playlist")
            String streamPath) {
    }

    public record PageResponse<T>(List<T> content, int page, int size, long totalElements, int totalPages) {
        public static <E, T> PageResponse<T> of(Page<E> page, Function<E, T> mapper) {
            return new PageResponse<>(page.getContent().stream().map(mapper).toList(),
                    page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
        }
    }

    public record PlaybackResponse(Long episodeId, String manifestUrl, Instant expiresAt) {
    }

    public record ProgressRequest(@Min(0) @Max(36000) int positionSeconds) {
    }

    public record ContinueWatchingItem(Long episodeId, String episodeName, int seasonNumber, int episodeNumber,
                                       String titleSlug, String titleName, String posterUrl,
                                       int positionSeconds, int durationSeconds, int percentWatched,
                                       Instant lastWatchedAt) {
    }

    /** {@code degraded} tells the UI the row may be incomplete because analytics was unavailable. */
    public record ContinueWatchingResponse(List<ContinueWatchingItem> items, boolean degraded) {
    }

    public record DashboardStats(long totalTitles, long published, long drafts, long archived,
                                 long episodes, long users) {
    }
}
