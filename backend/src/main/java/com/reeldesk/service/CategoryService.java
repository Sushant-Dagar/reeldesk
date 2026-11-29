package com.reeldesk.service;

import com.reeldesk.domain.Category;
import com.reeldesk.repo.CategoryRepository;
import com.reeldesk.web.dto.CatalogDtos.CategoryRequest;
import com.reeldesk.web.dto.CatalogDtos.CategoryView;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class CategoryService {

    private final CategoryRepository categories;

    public CategoryService(CategoryRepository categories) {
        this.categories = categories;
    }

    @Transactional(readOnly = true)
    public List<CategoryView> list() {
        return categories.findAllByOrderByNameAsc().stream().map(Mappers::category).toList();
    }

    @Transactional
    public CategoryView create(CategoryRequest req) {
        String slug = Slugs.slugify(req.name());
        if (categories.existsBySlug(slug)) {
            throw new ConflictException("Category '" + req.name().trim() + "' already exists");
        }
        return Mappers.category(categories.save(new Category(req.name().trim(), slug)));
    }
}
