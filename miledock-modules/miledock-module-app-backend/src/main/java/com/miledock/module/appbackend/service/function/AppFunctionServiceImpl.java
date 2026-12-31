package com.miledock.module.appbackend.service.function;

import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.HTTP_400;
import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.HTTP_403;
import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.HTTP_404;
import static com.miledock.framework.common.util.ServiceExceptionUtil.require;

import com.miledock.framework.common.exception.ErrorCode;
import com.miledock.framework.common.model.CurrentUser;
import com.miledock.module.appbackend.controller.client.function.vo.FunctionCreateReqVO;
import com.miledock.module.appbackend.controller.client.function.vo.FunctionRespVO;
import com.miledock.module.appbackend.controller.client.function.vo.FunctionSaveReqVO;
import com.miledock.module.appbackend.controller.client.function.vo.FunctionTestReqVO;
import com.miledock.module.appbackend.controller.client.function.vo.FunctionTestRespVO;
import com.miledock.module.appbackend.dal.mapper.AppFunctionMapper;
import com.miledock.module.system.api.permission.PermissionApi;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

/** 校验应用归属、保存草稿，并调度独立的 JavaScript 调试服务。 */
@Service
@RequiredArgsConstructor
public class AppFunctionServiceImpl implements AppFunctionService {
    private static final Pattern CENTER_CODE = Pattern.compile("[A-Za-z0-9][A-Za-z0-9_-]{0,63}");
    private static final Pattern FUNCTION_CODE = Pattern.compile("[a-z][A-Za-z0-9]{0,47}");
    private static final Pattern INVALID_NAME = Pattern.compile("[\\p{Cc}\\p{Cf}]");
    private static final int MAX_SOURCE_BYTES = 32 * 1024;
    private static final int MAX_EVENT_BYTES = 16 * 1024;
    private static final ErrorCode DUPLICATE_FUNCTION = new ErrorCode(409, "函数标识已存在");
    private static final ErrorCode INVALID_SOURCE = new ErrorCode(400, "JavaScript 源码不能为空且最多 32 KiB");
    private static final ErrorCode INVALID_EVENT = new ErrorCode(400, "测试参数必须是 JSON 对象且最多 16 KiB");
    private static final String STARTER = """
            async function handler(event) {
                return { received: event };
            }
            """;

    private final AppFunctionMapper functions;
    private final CurrentUser currentUser;
    private final PermissionApi permissions;
    private final JsonMapper json;
    private final FunctionRuntimeClient runtime;

    @Override
    public List<FunctionRespVO> list(String centerCode) {
        long ownerId = ownerId();
        require(CENTER_CODE.matcher(centerCode).matches(), HTTP_400);
        return functions.list(ownerId, centerCode);
    }

    @Override
    public FunctionRespVO get(String centerCode, String functionCode) {
        long ownerId = ownerId();
        require(CENTER_CODE.matcher(centerCode).matches() && FUNCTION_CODE.matcher(functionCode).matches(), HTTP_400);
        return requireFunction(functions.find(ownerId, centerCode, functionCode));
    }

    @Override
    @Transactional
    public FunctionRespVO create(FunctionCreateReqVO request) {
        long ownerId = ownerId();
        require(!INVALID_NAME.matcher(request.name()).find() && !INVALID_NAME.matcher(request.appName()).find(), HTTP_400);
        Long applicationId = functions.ensureApplication(ownerId, request.centerCode(),
                UUID.randomUUID().toString(), request.appName().strip());
        require(applicationId != null, HTTP_403);
        FunctionRespVO function = functions.insert(applicationId, request.functionCode(), request.name().strip(), STARTER);
        require(function != null, DUPLICATE_FUNCTION);
        return function;
    }

    @Override
    public FunctionRespVO save(FunctionSaveReqVO request) {
        long ownerId = ownerId();
        String source = request.source();
        require(source.indexOf('\0') < 0 && source.getBytes(StandardCharsets.UTF_8).length <= MAX_SOURCE_BYTES,
                INVALID_SOURCE);
        return requireFunction(functions.save(ownerId, request.centerCode(), request.functionCode(), source));
    }

    @Override
    public FunctionTestRespVO test(FunctionTestReqVO request) {
        FunctionRespVO function = get(request.centerCode(), request.functionCode());
        require(request.event().isObject() && json.writeValueAsBytes(request.event()).length <= MAX_EVENT_BYTES,
                INVALID_EVENT);
        return runtime.execute(function.source(), request.event());
    }

    private long ownerId() {
        Long userId = currentUser.id();
        require(userId != null && userId > 0 && permissions.isEnabledUser(userId), HTTP_403);
        return userId;
    }

    private FunctionRespVO requireFunction(FunctionRespVO function) {
        require(function != null, HTTP_404);
        return function;
    }
}
