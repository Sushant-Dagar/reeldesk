package com.reeldesk.service;

import com.reeldesk.config.ReelDeskProperties;
import com.reeldesk.domain.Episode;
import com.reeldesk.domain.TitleStatus;
import com.reeldesk.repo.EpisodeRepository;
import com.reeldesk.security.JwtPrincipal;
import com.reeldesk.web.dto.CatalogDtos.PlaybackResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

@Service
public class PlaybackService {

    private final EpisodeRepository episodes;
    private final UrlSigner signer;
    private final String cdnBaseUrl;
    private final Duration ttl;
    private final Clock clock;

    public PlaybackService(EpisodeRepository episodes, ReelDeskProperties properties, Clock clock) {
        this.episodes = episodes;
        this.signer = new UrlSigner(properties.playback().signingKey());
        this.cdnBaseUrl = properties.playback().cdnBaseUrl().replaceAll("/+$", "");
        this.ttl = properties.playback().ttl();
        this.clock = clock;
    }

    /** Viewers can play only published titles; editors and admins can preview drafts. */
    @Transactional(readOnly = true)
    public PlaybackResponse manifestFor(Long episodeId, JwtPrincipal viewer) {
        Episode episode = episodes.findWithTitleById(episodeId)
                .orElseThrow(() -> new NotFoundException("Episode not found"));
        boolean live = episode.getTitle().getStatus() == TitleStatus.PUBLISHED;
        if (!live && !viewer.role().isStaff()) {
            throw new NotFoundException("Episode not found");
        }
        Instant expiresAt = clock.instant().plus(ttl);
        String path = "/" + episode.getStreamPath().replaceAll("^/+", "");
        String url = cdnBaseUrl + path + "?exp=" + expiresAt.getEpochSecond() + "&sig=" + signer.sign(path, expiresAt);
        return new PlaybackResponse(episode.getId(), url, expiresAt);
    }
}
