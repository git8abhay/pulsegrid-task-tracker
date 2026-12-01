package com.pulsegrid.dto.common;

import org.springframework.data.domain.Page;

import java.util.List;

/**
 * Standard paginated API response envelope.
 */
public record PagedResponse<T>(
        List<T> content,
        long totalElements,
        int totalPages,
        int page,
        int size
) {
    public static <T> PagedResponse<T> of(Page<T> pageData) {
        return new PagedResponse<>(
                pageData.getContent(),
                pageData.getTotalElements(),
                pageData.getTotalPages(),
                pageData.getNumber(),
                pageData.getSize()
        );
    }
}
