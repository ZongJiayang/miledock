package com.miledock.framework.mybatis.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.miledock.framework.common.page.PageParam;

/** 统一分页限制。 */
public interface BaseMapperX<T> extends BaseMapper<T> {
    default Page<T> page(PageParam req) {
        return new Page<>(
                Math.max(1, req.getPageNo()), Math.min(100, Math.max(1, req.getPageSize())));
    }
}
