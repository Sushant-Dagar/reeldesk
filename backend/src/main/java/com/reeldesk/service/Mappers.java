package com.reeldesk.service;

import com.reeldesk.domain.AppUser;
import com.reeldesk.domain.Category;
import com.reeldesk.domain.Episode;
import com.reeldesk.domain.Title;
import com.reeldesk.web.dto.AuthDtos.UserView;
import com.reeldesk.web.dto.CatalogDtos.CategoryView;
import com.reeldesk.web.dto.CatalogDtos.EpisodeView;
import com.reeldesk.web.dto.CatalogDtos.TitleDetail;
import com.reeldesk.web.dto.CatalogDtos.TitleSummary;

public final class Mappers {

    private Mappers() {
    }

    public static UserView user(AppUser u) {
        return new UserView(u.getId(), u.getEmail(), u.getDisplayName(), u.getRole());
    }

    public static CategoryView category(Category c) {
        return c == null ? null : new CategoryView(c.getId(), c.getName(), c.getSlug());
    }

    public static EpisodeView episode(Episode e) {
        return new EpisodeView(e.getId(), e.getSeasonNumber(), e.getEpisodeNumber(), e.getName(), e.getDurationSeconds());
    }

    public static TitleSummary summary(Title t) {
        return new TitleSummary(t.getId(), t.getSlug(), t.getName(), t.getType(), t.getStatus(), t.getReleaseYear(),
                t.getMaturityRating(), t.getPosterUrl(), t.getCategory() == null ? null : t.getCategory().getName());
    }

    public static TitleDetail detail(Title t) {
        return new TitleDetail(t.getId(), t.getSlug(), t.getName(), t.getDescription(), t.getType(), t.getStatus(),
                t.getReleaseYear(), t.getMaturityRating(), t.getPosterUrl(), category(t.getCategory()),
                t.getEpisodes().stream().map(Mappers::episode).toList(), t.getVersion(),
                t.getPublishedAt(), t.getUpdatedAt());
    }
}
