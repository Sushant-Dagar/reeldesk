package com.reeldesk.web;

import com.reeldesk.security.JwtPrincipal;
import com.reeldesk.watch.WatchProgressService;
import com.reeldesk.web.dto.CatalogDtos.ContinueWatchingResponse;
import com.reeldesk.web.dto.CatalogDtos.ProgressRequest;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@Tag(name = "Watch progress")
public class WatchProgressController {

    private final WatchProgressService watchProgress;

    public WatchProgressController(WatchProgressService watchProgress) {
        this.watchProgress = watchProgress;
    }

    /** Called by the player every ~15 s; 202 because the write is processed asynchronously via Kafka. */
    @PostMapping("/api/playback/episodes/{id}/progress")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public void progress(@PathVariable Long id, @Valid @RequestBody ProgressRequest body,
                         @AuthenticationPrincipal JwtPrincipal principal) {
        watchProgress.recordProgress(id, principal, body.positionSeconds());
    }

    @GetMapping("/api/me/continue-watching")
    public ContinueWatchingResponse continueWatching(@RequestParam(defaultValue = "10") int limit,
                                                     @AuthenticationPrincipal JwtPrincipal principal) {
        return watchProgress.continueWatching(principal, limit);
    }
}
