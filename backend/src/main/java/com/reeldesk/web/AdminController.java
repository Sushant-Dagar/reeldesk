package com.reeldesk.web;

import com.reeldesk.domain.TitleStatus;
import com.reeldesk.service.CategoryService;
import com.reeldesk.service.DashboardService;
import com.reeldesk.service.TitleService;
import com.reeldesk.web.dto.CatalogDtos.*;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin")
@Tag(name = "Admin CMS")
public class AdminController {

    private final TitleService titleService;
    private final CategoryService categoryService;
    private final DashboardService dashboardService;

    public AdminController(TitleService titleService, CategoryService categoryService, DashboardService dashboardService) {
        this.titleService = titleService;
        this.categoryService = categoryService;
        this.dashboardService = dashboardService;
    }

    @GetMapping("/dashboard")
    public DashboardStats dashboard() {
        return dashboardService.stats();
    }

    @GetMapping("/titles")
    public PageResponse<TitleSummary> titles(@RequestParam(required = false) TitleStatus status,
                                             @RequestParam(required = false) String q,
                                             @RequestParam(defaultValue = "0") int page,
                                             @RequestParam(defaultValue = "20") int size) {
        var pageable = PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, 100),
                Sort.by(Sort.Direction.DESC, "updatedAt").and(Sort.by("id")));
        return titleService.adminList(status, q, pageable);
    }

    @GetMapping("/titles/{id}")
    public TitleDetail title(@PathVariable Long id) {
        return titleService.adminDetail(id);
    }

    @PostMapping("/titles")
    @ResponseStatus(HttpStatus.CREATED)
    public TitleDetail create(@Valid @RequestBody TitleRequest req) {
        return titleService.create(req);
    }

    @PutMapping("/titles/{id}")
    public TitleDetail update(@PathVariable Long id, @Valid @RequestBody TitleRequest req) {
        return titleService.update(id, req);
    }

    @PostMapping("/titles/{id}/publish")
    public TitleDetail publish(@PathVariable Long id) {
        return titleService.publish(id);
    }

    @PostMapping("/titles/{id}/unpublish")
    public TitleDetail unpublish(@PathVariable Long id) {
        return titleService.unpublish(id);
    }

    @DeleteMapping("/titles/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        titleService.delete(id);
    }

    @PostMapping("/titles/{id}/episodes")
    @ResponseStatus(HttpStatus.CREATED)
    public TitleDetail addEpisode(@PathVariable Long id, @Valid @RequestBody EpisodeRequest req) {
        return titleService.addEpisode(id, req);
    }

    @DeleteMapping("/episodes/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteEpisode(@PathVariable Long id) {
        titleService.deleteEpisode(id);
    }

    @PostMapping("/categories")
    @ResponseStatus(HttpStatus.CREATED)
    public CategoryView createCategory(@Valid @RequestBody CategoryRequest req) {
        return categoryService.create(req);
    }
}
