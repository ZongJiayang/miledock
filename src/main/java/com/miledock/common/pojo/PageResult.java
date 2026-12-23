package com.miledock.common.pojo;

import java.util.List;
import java.util.function.Function;

public record PageResult<T>(long total, List<T> list) {
    public <R> PageResult<R> map(Function<T, R> converter) {
        return new PageResult<>(total, list.stream().map(converter).toList());
    }
}
