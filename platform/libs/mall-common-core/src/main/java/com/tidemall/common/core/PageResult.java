package com.tidemall.common.core;

import java.util.List;

public record PageResult<T>(List<T> items, int page, int size, long total) {

    public PageResult {
        items = List.copyOf(items);
        if (page < 1 || size < 1) {
            throw new IllegalArgumentException("page and size must be >= 1");
        }
    }

    public boolean hasNext() {
        return (long) page * size < total;
    }
}
