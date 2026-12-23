package com.miledock.framework.mybatis;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.miledock.common.pojo.PageParam;
import com.miledock.common.pojo.PageResult;

public interface BaseMapperX<T> extends BaseMapper<T> {
    /** 排序列由业务 Mapper 通过 wrapper 指定，两个分支保持同一排序。 */
    default PageResult<T> selectPage(PageParam param, Wrapper<T> wrapper) {
        int size = param.getPageSize();
        if (size == PageParam.PAGE_SIZE_NONE) {
            var rows = selectList(wrapper);
            return new PageResult<>(rows.size(), rows);
        }
        if (param.getPageNo() < 1 || size < 1 || size > PageParam.MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("分页参数超出范围");
        }
        var page = selectPage(new Page<T>(param.getPageNo(), size), wrapper);
        return new PageResult<>(page.getTotal(), page.getRecords());
    }
}
