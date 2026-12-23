package com.miledock.module.system.service.role;

import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.*;
import static com.miledock.framework.common.util.ServiceExceptionUtil.*;
import static com.miledock.module.system.enums.ErrorCodeConstants.*;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.miledock.framework.common.enums.CommonStatusEnum;
import com.miledock.framework.common.page.PageResult;
import com.miledock.module.system.controller.admin.role.vo.RolePageReqVO;
import com.miledock.module.system.controller.admin.role.vo.RoleRespVO;
import com.miledock.module.system.controller.admin.role.vo.RoleSaveReqVO;
import com.miledock.module.system.controller.admin.role.vo.RoleStatusReqVO;
import com.miledock.module.system.convert.role.RoleConvert;
import com.miledock.module.system.dal.dataobject.RoleDO;
import com.miledock.module.system.dal.dataobject.RoleMenuDO;
import com.miledock.module.system.dal.dataobject.UserRoleDO;
import com.miledock.module.system.dal.mapper.RoleMapper;
import com.miledock.module.system.dal.mapper.RoleMenuMapper;
import com.miledock.module.system.dal.mapper.UserRoleMapper;
import com.miledock.module.system.enums.RoleType;
import com.miledock.module.user.api.role.RoleCodes;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** 角色管理实现。 */
@Service
@RequiredArgsConstructor
public class RoleServiceImpl implements RoleService {
    private final UserRoleMapper bindings;
    private final RoleMapper roles;
    private final RoleConvert convert;
    private final RoleMenuMapper grants;

    private RoleDO existing(long id) {
        var obj = roles.selectById(id);
        require(obj != null, HTTP_404);
        return obj;
    }

    @Override
    public RoleRespVO get(long id) {
        return convert.view(existing(id));
    }

    @Transactional
    @Override
    public Long create(RoleSaveReqVO req) {
        require(req.id() == null, HTTP_400);
        return save(req);
    }

    @Transactional
    @Override
    public void update(RoleSaveReqVO req) {
        require(req.id() != null, HTTP_400);
        save(req);
    }

    @Override
    public PageResult<RoleRespVO> page(RolePageReqVO req) {
        var page =
                roles.selectPage(
                        roles.page(req),
                        Wrappers.<RoleDO>lambdaQuery()
                                .like(req.getName() != null, RoleDO::getName, req.getName())
                                .like(req.getCode() != null, RoleDO::getCode, req.getCode())
                                .eq(req.getStatus() != null, RoleDO::getStatus, req.getStatus())
                                .orderByAsc(RoleDO::getSort, RoleDO::getId));
        return new PageResult<>(
                page.getRecords().stream().map(convert::view).toList(), page.getTotal());
    }

    @Override
    public List<RoleRespVO> simpleList() {
        return roles
                .selectList(
                        Wrappers.<RoleDO>lambdaQuery()
                                .eq(RoleDO::getStatus, CommonStatusEnum.ENABLED)
                                .orderByAsc(RoleDO::getSort, RoleDO::getId))
                .stream()
                .map(convert::view)
                .toList();
    }

    private Long save(RoleSaveReqVO req) {
        roles.lock();
        var obj = convert.entity(req);
        if (req.id() == null) {
            require(!isBuiltInCode(req.code()), HTTP_409);
            obj.setType(RoleType.CUSTOM.name());
            roles.insert(obj);
        } else {
            var old = existing(req.id());
            if (RoleType.BUILTIN.name().equals(old.getType()))
                require(
                        old.getCode().equals(req.code())
                                && req.status() == CommonStatusEnum.ENABLED,
                        PROTECTED);
            else require(!isBuiltInCode(req.code()), HTTP_409);
            roles.updateById(obj);
        }
        return obj.getId();
    }

    private static boolean isBuiltInCode(String code) {
        return RoleCodes.SUPER_ADMIN.equals(code)
                || RoleCodes.ADMIN.equals(code)
                || RoleCodes.USER.equals(code);
    }

    @Transactional
    @Override
    public void status(RoleStatusReqVO req) {
        roles.lock();
        var obj = existing(req.id());
        require(RoleType.CUSTOM.name().equals(obj.getType()), PROTECTED);
        obj.setStatus(req.status());
        roles.updateById(obj);
    }

    @Transactional
    @Override
    public void delete(long id) {
        roles.lock();
        require(RoleType.CUSTOM.name().equals(existing(id).getType()), PROTECTED);
        bindings.delete(Wrappers.<UserRoleDO>lambdaQuery().eq(UserRoleDO::getRoleId, id));
        grants.delete(Wrappers.<RoleMenuDO>lambdaQuery().eq(RoleMenuDO::getRoleId, id));
        roles.deleteById(id);
    }
}
