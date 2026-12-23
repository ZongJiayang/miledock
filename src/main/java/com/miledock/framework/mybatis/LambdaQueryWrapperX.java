package com.miledock.framework.mybatis;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;

public class LambdaQueryWrapperX<T> extends LambdaQueryWrapper<T> {
    public LambdaQueryWrapperX<T> eqIfPresent(SFunction<T, ?> column, Object value) {
        eq(value != null, column, value);
        return this;
    }

    public LambdaQueryWrapperX<T> likeIfPresent(SFunction<T, ?> column, String value) {
        if (value != null && !value.isBlank()) {
            like(column, value.strip());
        }
        return this;
    }
}
