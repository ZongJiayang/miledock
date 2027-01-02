package com.miledock.module.app.service.center;

import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.HTTP_403;
import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.HTTP_404;
import static com.miledock.framework.common.util.ServiceExceptionUtil.require;

import com.miledock.framework.common.exception.ErrorCode;
import com.miledock.framework.common.exception.ServiceException;
import com.miledock.framework.common.model.CurrentUser;
import com.miledock.module.app.controller.client.center.vo.CenterAppCreateReqVO;
import com.miledock.module.app.controller.client.center.vo.CenterAppCreateReqVO.Appearance;
import com.miledock.module.app.controller.client.center.vo.CenterAppPublishReqVO;
import com.miledock.module.app.controller.client.center.vo.CenterAppRespVO;
import com.miledock.module.app.controller.client.center.vo.CenterAppStatusReqVO;
import com.miledock.module.app.controller.client.center.vo.CenterAppUpdateReqVO;
import com.miledock.module.app.dal.mapper.AppCenterMapper;
import com.miledock.module.system.api.permission.PermissionApi;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

/** 管理当前用户的应用卡片，并为各应用服务分配统一的关联编码。 */
@Service
@RequiredArgsConstructor
public class AppCenterService {
    private static final ErrorCode INVALID_APPEARANCE = new ErrorCode(400, "请选择有效的应用图标");
    private static final Pattern SYMBOL = Pattern.compile("[a-z][a-zA-Z0-9]{0,23}");
    private static final Pattern COLOR = Pattern.compile("#[0-9a-fA-F]{6}");
    private static final Pattern PNG = Pattern.compile("data:image/png;base64,[A-Za-z0-9+/]++={0,2}");

    private final AppCenterMapper apps;
    private final CurrentUser currentUser;
    private final PermissionApi permissions;
    private final JsonMapper json;

    /**
     * 读取当前账号的应用卡片，包括停用应用。查询不写入应用状态。
     *
     * @return 按最后更新时间倒序排列的卡片
     * @throws ServiceException 当前账号不是有效的平台用户
     */
    public List<CenterAppRespVO> list() {
        return apps.listByOwner(ownerId());
    }

    /**
     * 在同一事务中写入应用信息、图标和新编码。应用默认启用，事务失败时不保留记录。
     *
     * @param request 已通过请求参数校验的应用信息
     * @return 已落库的应用卡片
     * @throws ServiceException 当前账号无效或图标字段与图标类型不匹配
     */
    @Transactional
    public CenterAppRespVO create(CenterAppCreateReqVO request) {
        long owner = ownerId();
        validateAppearance(request.appearance());
        String code = UUID.randomUUID().toString();
        return apps.create(owner, code, "app-" + code, request.name().strip(),
                request.description() == null ? null : request.description().strip(),
                json.writeValueAsString(request.appearance()));
    }

    /**
     * 在一个事务中更新当前账号应用的资料，保留编码、启停状态和已关联的网页及后端资源。
     *
     * @param request 已校验的应用编码、名称、可选简介及图标
     * @return 本次更新后由数据库返回的卡片
     * @throws ServiceException 账号无效、图标格式不匹配，或应用不可访问
     */
    @Transactional
    public CenterAppRespVO update(CenterAppUpdateReqVO request) {
        long owner = ownerId();
        String appearanceJson = null;
        if (request.appearance() != null) {
            validateAppearance(request.appearance());
            appearanceJson = json.writeValueAsString(request.appearance());
        }
        CenterAppRespVO updated = apps.updateProfile(owner, request.appCode(), request.name().strip(),
                request.description() == null ? null : request.description().strip(), appearanceJson);
        require(updated != null, HTTP_404);
        return updated;
    }

    /**
     * 启用或停用当前账号的应用，保留编码、发布状态、网页与本机空间关联。
     * 停用后应用不再出现在可运行列表，网页上传与后端数据接口同步暂停。
     *
     * @param request 应用编码与目标状态
     * @return 更新后的应用卡片
     * @throws ServiceException 账号无效或应用不可访问
     */
    @Transactional
    public CenterAppRespVO updateStatus(CenterAppStatusReqVO request) {
        CenterAppRespVO updated = apps.updateStatus(ownerId(), request.appCode(), request.status());
        require(updated != null, HTTP_404);
        return updated;
    }

    /**
     * 发布或取消发布当前账号的应用；发布状态与启停状态相互独立。
     *
     * @param request 应用编码与目标发布状态
     * @return 更新后的应用卡片
     * @throws ServiceException 账号无效或应用不可访问
     */
    @Transactional
    public CenterAppRespVO publish(CenterAppPublishReqVO request) {
        CenterAppRespVO updated = apps.updatePublished(ownerId(), request.appCode(), request.published());
        require(updated != null, HTTP_404);
        return updated;
    }

    /**
     * 删除当前账号的应用记录及其网页正文与资源，删除后不可恢复。
     *
     * @param appCode 应用中心编码
     * @throws ServiceException 账号无效或应用不可访问
     */
    @Transactional
    public void delete(String appCode) {
        require(apps.deleteByOwnerAndCenter(ownerId(), appCode) > 0, HTTP_404);
    }

    /**
     * 校验图标类型及对应字段，确保持久化的颜色和图片地址可安全用于卡片。
     *
     * @param appearance 用户所选的内置图标或 PNG 数据
     * @throws ServiceException 图标格式错误或包含其他类型的字段
     */
    private void validateAppearance(Appearance appearance) {
        if ("symbol".equals(appearance.type())) {
            require(appearance.icon() != null && SYMBOL.matcher(appearance.icon()).matches()
                    && appearance.background() != null && COLOR.matcher(appearance.background()).matches()
                    && appearance.src() == null, INVALID_APPEARANCE);
            return;
        }
        require(appearance.src() != null && PNG.matcher(appearance.src()).matches()
                && appearance.icon() == null && appearance.background() == null, INVALID_APPEARANCE);
    }

    /**
     * 从登录上下文取当前平台账号并检查启用状态，无写入操作。
     *
     * @return 应用所有者的平台账号 ID
     * @throws ServiceException 登录身份不是已启用的平台账号
     */
    private long ownerId() {
        Long userId = currentUser.id();
        require(userId != null && userId > 0 && permissions.isEnabledUser(userId), HTTP_403);
        return userId;
    }
}
