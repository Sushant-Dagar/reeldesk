package com.reeldesk.service;

import com.reeldesk.domain.TitleStatus;
import com.reeldesk.repo.AppUserRepository;
import com.reeldesk.repo.EpisodeRepository;
import com.reeldesk.repo.TitleRepository;
import com.reeldesk.web.dto.CatalogDtos.DashboardStats;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DashboardService {

    private final TitleRepository titles;
    private final EpisodeRepository episodes;
    private final AppUserRepository users;

    public DashboardService(TitleRepository titles, EpisodeRepository episodes, AppUserRepository users) {
        this.titles = titles;
        this.episodes = episodes;
        this.users = users;
    }

    @Transactional(readOnly = true)
    public DashboardStats stats() {
        return new DashboardStats(titles.count(), titles.countByStatus(TitleStatus.PUBLISHED),
                titles.countByStatus(TitleStatus.DRAFT), titles.countByStatus(TitleStatus.ARCHIVED),
                episodes.count(), users.count());
    }
}
