package com.miledock.framework.satoken.context;

import cn.dev33.satoken.context.SaHolder;
import cn.dev33.satoken.stp.StpUtil;

import com.miledock.framework.common.model.CurrentUser;

import org.springframework.stereotype.Component;

/** 当前请求登录上下文。 */
@Component
public class LoginContext implements CurrentUser {
    public Long id() {
        if (!SaHolder.getContext().isValid()) return null;
        Object id = StpUtil.getLoginIdDefaultNull();
        return id == null ? null : Long.valueOf(id.toString());
    }

    public long requiredId() {
        return StpUtil.getLoginIdAsLong();
    }
}
