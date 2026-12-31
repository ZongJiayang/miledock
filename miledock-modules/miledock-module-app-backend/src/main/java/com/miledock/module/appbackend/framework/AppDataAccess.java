package com.miledock.module.appbackend.framework;

import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.HTTP_403;
import static com.miledock.framework.common.util.ServiceExceptionUtil.exception;

import com.miledock.framework.common.model.CurrentUser;
import com.miledock.module.appbackend.enums.AppDataErrors;
import com.miledock.module.system.api.permission.PermissionApi;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.regex.Pattern;

/** 解析当前平台用户并校验其应用归属，拒绝将其他业务身份当作应用所有者。 */
@Component
@RequiredArgsConstructor
public class AppDataAccess {
    public static final Pattern CENTER_CODE = Pattern.compile("[A-Za-z0-9][A-Za-z0-9_-]{0,63}");
    public static final Pattern APP_NAME = Pattern.compile("[^<>\\p{Cc}\\p{Cf}]{1,128}");

    private final CurrentUser currentUser;
    private final PermissionApi permissions;

    /** 返回已启用的平台用户 ID，作为应用所有者标识。 */
    public long ownerId() {
        Long userId = currentUser.id();
        if (userId == null || userId <= 0 || !permissions.isEnabledUser(userId)) {
            throw exception(HTTP_403);
        }
        return userId;
    }

    /** 规范化应用名称，非法字符或超长时拒绝。 */
    public static String normalizeAppName(String name) {
        if (name == null) {
            throw exception(AppDataErrors.APP_NOT_FOUND);
        }
        String trimmed = name.strip();
        if (!APP_NAME.matcher(trimmed).matches()) {
            throw exception(AppDataErrors.APP_NOT_FOUND);
        }
        return trimmed;
    }
}
