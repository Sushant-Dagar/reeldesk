package com.reeldesk.web;

import com.reeldesk.security.JwtPrincipal;
import com.reeldesk.service.PlaybackService;
import com.reeldesk.web.dto.CatalogDtos.PlaybackResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Playback")
public class PlaybackController {

    private final PlaybackService playbackService;

    public PlaybackController(PlaybackService playbackService) {
        this.playbackService = playbackService;
    }

    @GetMapping("/api/playback/episodes/{id}")
    public PlaybackResponse play(@PathVariable Long id, @AuthenticationPrincipal JwtPrincipal principal) {
        return playbackService.manifestFor(id, principal);
    }
}
