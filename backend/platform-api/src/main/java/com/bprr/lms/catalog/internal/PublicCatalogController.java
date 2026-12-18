package com.bprr.lms.catalog.internal;

import com.bprr.lms.catalog.internal.CatalogViews.*;
import com.bprr.lms.catalog.internal.search.CourseSearch;
import com.bprr.lms.shared.error.ApiException;
import com.bprr.lms.shared.web.PageResponse;
import com.bprr.lms.shared.web.Paging;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Catalog")
class PublicCatalogController {
    private static final Set<String> SORTS = Set.of("relevance", "newest", "popular", "rating", "price_asc", "price_desc");
    private static final Set<String> LEVELS = Set.of("BEGINNER", "INTERMEDIATE", "ADVANCED", "ALL_LEVELS");
    private final CatalogService catalog;
    private final CategoryRepository categories;

    PublicCatalogController(CatalogService catalog, CategoryRepository categories) {
        this.catalog = catalog;
        this.categories = categories;
    }

    @GetMapping("/categories")
    ResponseEntity<List<CategoryView>> categories() {
        return ResponseEntity.ok().cacheControl(CacheControl.maxAge(Duration.ofMinutes(5)).cachePublic()).body(catalog.categories());
    }

    @Operation(summary = "Search and browse published courses")
    @GetMapping("/courses")
    PageResponse<CourseCard> search(@RequestParam(required = false) String q, @RequestParam(required = false) String category,
                                    @RequestParam(required = false) String level, @RequestParam(required = false) String language,
                                    @RequestParam(required = false) Boolean free, @RequestParam(required = false) Integer minRating,
                                    @RequestParam(required = false) Boolean subscription, @RequestParam(required = false) UUID instructorId,
                                    @RequestParam(required = false) String sort, @RequestParam(defaultValue = "0") int page,
                                    @RequestParam(defaultValue = "20") int size) {
        if (q != null && q.length() > 200) throw ApiException.badRequest("query_too_long", "Search query is too long");
        if (sort != null && !SORTS.contains(sort)) throw ApiException.badRequest("invalid_sort", "Allowed sorts: " + SORTS);
        if (level != null && !LEVELS.contains(level)) throw ApiException.badRequest("invalid_level", "Allowed levels: " + LEVELS);
        if (minRating != null && (minRating < 1 || minRating > 5)) throw ApiException.badRequest("invalid_rating", "minRating must be 1-5");
        if (page < 0) throw ApiException.badRequest("invalid_page", "page must be >= 0");
        UUID categoryId = category == null ? null : categories.findBySlug(category).map(Category::getId)
                .orElseThrow(() -> ApiException.badRequest("invalid_category", "Unknown category " + category));
        return catalog.search(new CourseSearch.Query(q, categoryId, level, language, free, minRating, subscription, instructorId, sort,
                page, Math.clamp(size, 1, Paging.MAX_SIZE)));
    }

    @GetMapping("/courses/{slug}")
    CourseDetail detail(@PathVariable String slug) {
        return catalog.detail(slug);
    }

    @GetMapping("/courses/{slug}/related")
    List<CourseCard> related(@PathVariable String slug, @RequestParam(defaultValue = "6") int limit) {
        return catalog.related(slug, Math.clamp(limit, 1, 20));
    }

    @GetMapping("/instructors/{instructorId}/courses")
    PageResponse<CourseCard> byInstructor(@PathVariable UUID instructorId, @RequestParam(defaultValue = "0") int page,
                                          @RequestParam(defaultValue = "20") int size) {
        return catalog.search(new CourseSearch.Query(null, null, null, null, null, null, null, instructorId, "newest", Math.max(0, page),
                Math.clamp(size, 1, Paging.MAX_SIZE)));
    }
}
