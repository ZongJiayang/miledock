package com.miledock.module.user.controller.vo;

import com.miledock.common.pojo.PageParam;
import com.miledock.module.user.domain.UserStatus;
import com.miledock.module.user.domain.query.UserQuery;
import jakarta.validation.constraints.Size;

public class UserPageReqVO extends PageParam {
    @Size(max = 32)
    private String username;
    private UserStatus status;

    public void setUsername(String username) {
        this.username = username;
    }

    public void setStatus(UserStatus status) {
        this.status = status;
    }

    public UserQuery toQuery() {
        return new UserQuery(username, status);
    }
}
