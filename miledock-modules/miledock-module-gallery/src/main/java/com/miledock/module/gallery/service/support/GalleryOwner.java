package com.miledock.module.gallery.service.support;

import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.HTTP_403;
import static com.miledock.framework.common.util.ServiceExceptionUtil.require;

import com.miledock.framework.common.model.CurrentUser;
import com.miledock.module.system.api.permission.PermissionApi;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** 图库所有接口统一的账号范围校验：仅已启用的平台账号可访问自己的图库。 */
@Component
@RequiredArgsConstructor
public class GalleryOwner {
    private final CurrentUser currentUser;
    private final PermissionApi permissions;

    /** 返回当前登录的平台账号 ID，非平台账号或已停用时拒绝访问。 */
    public long requireOwnerId() {
        Long userId = currentUser.id();
        require(userId != null && userId > 0 && permissions.isEnabledUser(userId), HTTP_403);
        return userId;
    }
}
