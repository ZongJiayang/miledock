package com.miledock.module.system.service.role;

import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.HTTP_400;
import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.HTTP_404;
import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.HTTP_409;
import static com.miledock.framework.common.util.ServiceExceptionUtil.exception;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.miledock.framework.common.enums.CommonStatusEnum;
import com.miledock.framework.common.model.CurrentUser;
import com.miledock.framework.common.page.PageResult;
import com.miledock.module.system.controller.admin.role.vo.RoleCreateReqVO;
import com.miledock.module.system.controller.admin.role.vo.RoleDeleteReqVO;
import com.miledock.module.system.controller.admin.role.vo.RolePageReqVO;
import com.miledock.module.system.controller.admin.role.vo.RoleRespVO;
import com.miledock.module.system.controller.admin.role.vo.RoleStatusReqVO;
import com.miledock.module.system.controller.admin.role.vo.RoleUpdateReqVO;
import com.miledock.module.system.dal.dataobject.SysRoleDO;
import com.miledock.module.system.dal.mapper.SysRoleMapper;
import com.miledock.module.system.dal.mapper.SysRoleMenuMapper;
import com.miledock.module.system.dal.mapper.SysRolePermissionMapper;
import com.miledock.module.system.dal.mapper.SysUserRoleMapper;
import com.miledock.module.system.framework.SaftokenPermissionSupport;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** 角色定义维护。内置角色编码不可变更、不可停用、不可删除。 */
@Service
@RequiredArgsConstructor
public class RoleServiceImpl implements RoleService {
    private final SysRoleMapper roles;
    private final SysUserRoleMapper userRoles;
    private final SysRolePermissionMapper rolePermissions;
    private final SysRoleMenuMapper roleMenus;
    private final CurrentUser currentUser;

    @Override
    @Transactional
    public Long create(RoleCreateReqVO request) {
        String code = requireTrim(request.getCode());
        String name = requireTrim(request.getName());
        if (countByCode(code, null) > 0) {
            throw exception(HTTP_409);
        }
        SysRoleDO role = new SysRoleDO();
        role.setCode(code);
        role.setName(name);
        role.setRemark(blankToNull(request.getRemark()));
        role.setStatus(CommonStatusEnum.ENABLED);
        roles.insert(role);
        return role.getId();
    }

    @Override
    @Transactional
    public void update(RoleUpdateReqVO request) {
        SysRoleDO role = require(roles.lockById(request.getId()));
        String code = requireTrim(request.getCode());
        String name = requireTrim(request.getName());
        if (SaftokenPermissionSupport.isBuiltinRole(role.getCode()) && !code.equals(role.getCode())) {
            throw exception(HTTP_400);
        }
        if (!code.equals(role.getCode()) && countByCode(code, role.getId()) > 0) {
            throw exception(HTTP_409);
        }
        role.setCode(code);
        role.setName(name);
        role.setRemark(blankToNull(request.getRemark()));
        roles.updateById(role);
    }

    @Override
    @Transactional
    public void delete(RoleDeleteReqVO request) {
        SysRoleDO role = require(roles.lockById(request.getId()));
        if (SaftokenPermissionSupport.isBuiltinRole(role.getCode())) {
            throw exception(HTTP_400);
        }
        Long actor = currentUser.id();
        userRoles.deleteAllByRoleId(role.getId(), actor);
        rolePermissions.deleteAllByRoleId(role.getId(), actor);
        roleMenus.deleteAllByRoleId(role.getId(), actor);
        roles.deleteById(role.getId());
    }

    @Override
    @Transactional
    public void updateStatus(RoleStatusReqVO request) {
        SysRoleDO role = require(roles.lockById(request.getId()));
        if (request.getStatus() == CommonStatusEnum.DISABLED
                && SaftokenPermissionSupport.isBuiltinRole(role.getCode())) {
            throw exception(HTTP_400);
        }
        role.setStatus(request.getStatus());
        roles.updateById(role);
    }

    @Override
    public RoleRespVO get(Long id) {
        return toResp(require(roles.selectById(id)));
    }

    @Override
    public PageResult<RoleRespVO> page(RolePageReqVO request) {
        Page<SysRoleDO> page = roles.selectPage(new Page<>(request.getPageNo(), request.getPageSize()),
                Wrappers.<SysRoleDO>lambdaQuery()
                        .like(request.getCode() != null && !request.getCode().isBlank(), SysRoleDO::getCode,
                                request.getCode() == null ? null : request.getCode().strip())
                        .like(request.getName() != null && !request.getName().isBlank(), SysRoleDO::getName,
                                request.getName() == null ? null : request.getName().strip())
                        .eq(request.getStatus() != null, SysRoleDO::getStatus, request.getStatus())
                        .orderByDesc(SysRoleDO::getId));
        return new PageResult<>(page.getRecords().stream().map(this::toResp).toList(), page.getTotal());
    }

    @Override
    public List<RoleRespVO> simpleList() {
        return roles.selectList(Wrappers.<SysRoleDO>lambdaQuery()
                        .eq(SysRoleDO::getStatus, CommonStatusEnum.ENABLED).orderByAsc(SysRoleDO::getId))
                .stream().map(this::toResp).toList();
    }

    private long countByCode(String code, Long excludeId) {
        LambdaQueryWrapper<SysRoleDO> query = Wrappers.<SysRoleDO>lambdaQuery().eq(SysRoleDO::getCode, code);
        if (excludeId != null) {
            query.ne(SysRoleDO::getId, excludeId);
        }
        return roles.selectCount(query);
    }

    private SysRoleDO require(SysRoleDO role) {
        if (role == null) {
            throw exception(HTTP_404);
        }
        return role;
    }

    private RoleRespVO toResp(SysRoleDO role) {
        return new RoleRespVO(role.getId(), role.getCode(), role.getName(), role.getStatus(), role.getRemark(),
                role.getCreateTime(), role.getUpdateTime());
    }

    private String requireTrim(String value) {
        if (value == null) {
            throw exception(HTTP_400);
        }
        String trimmed = value.strip();
        if (trimmed.isEmpty()) {
            throw exception(HTTP_400);
        }
        return trimmed;
    }

    private String blankToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.strip();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
