package com.bprr.lms.shared.web;

import com.bprr.lms.shared.error.ApiException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.util.Map;

/** Builds bounded, whitelisted page requests so clients cannot sort by arbitrary columns or request huge pages. */
public final class Paging {
    public static final int MAX_SIZE = 100;

    private Paging() {}

    public static Pageable of(int page, int size, String sort, Map<String, Sort> allowedSorts, Sort defaultSort) {
        if (page < 0) throw ApiException.badRequest("invalid_page", "page must be >= 0");
        int bounded = Math.clamp(size, 1, MAX_SIZE);
        Sort s = defaultSort;
        if (sort != null && !sort.isBlank()) {
            s = allowedSorts.get(sort);
            if (s == null) throw ApiException.badRequest("invalid_sort", "Unsupported sort '" + sort + "'. Allowed: " + allowedSorts.keySet());
        }
        return PageRequest.of(page, bounded, s);
    }

    public static Pageable of(int page, int size, Sort sort) {
        return of(page, size, null, Map.of(), sort);
    }
}
