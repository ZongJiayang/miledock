package com.miledock.common.pojo;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

public class PageParam {
    /** 仅供内部查询使用，HTTP 请求必须通过 @Valid。 */
    public static final int PAGE_SIZE_NONE = -1;
    public static final int MAX_PAGE_SIZE = 200;

    @Min(1)
    private int pageNo = 1;

    @Min(1)
    @Max(MAX_PAGE_SIZE)
    private int pageSize = 10;

    public PageParam pagination() {
        var page = new PageParam();
        page.setPageNo(pageNo);
        page.setPageSize(pageSize);
        return page;
    }

    public int getPageNo() {
        return pageNo;
    }

    public void setPageNo(int pageNo) {
        this.pageNo = pageNo;
    }

    public int getPageSize() {
        return pageSize;
    }

    public void setPageSize(int pageSize) {
        this.pageSize = pageSize;
    }
}
