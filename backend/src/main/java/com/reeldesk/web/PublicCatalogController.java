package com.reeldesk.web;

import com.reeldesk.service.CategoryService;
import com.reeldesk.service.TitleService;
import com.reeldesk.web.dto.CatalogDtos.CategoryView;
import com.reeldesk.web.dto.CatalogDtos.PageResponse;
import com.reeldesk.web.dto.CatalogDtos.TitleDetail;
import com.reeldesk.web.dto.CatalogDtos.TitleSummary;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/public")
@Tag(name = "Public catalog")
public class PublicCatalogController {

    private final TitleService titleService;
    private final CategoryService categoryService;

    public PublicCatalogController(TitleService titleService, CategoryService categoryService) {
        this.titleService = titleService;
        this.categoryService = categoryService;
    }

    @GetMapping("/titles")
    public PageResponse<TitleSummary> titles(@RequestParam(required = false) String q,
                                             @RequestParam(required = false) String category,
                                             @RequestParam(defaultValue = "0") int page,
                                             @RequestParam(defaultValue = "24") int size) {
        var pageable = PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, 60),
                Sort.by(Sort.Direction.DESC, "publishedAt").and(Sort.by("id")));
        return titleService.publicCatalog(q, category, pageable);
    }

    @GetMapping("/titles/{slug}")
    public TitleDetail title(@PathVariable String slug) {
        return titleService.publicDetail(slug);
    }

    @GetMapping("/categories")
    public List<CategoryView> categories() {
        return categoryService.list();
    }
}
