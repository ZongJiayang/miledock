package com.miledock.application.rbac;

import com.miledock.domain.rbac.Role;
import com.miledock.domain.rbac.RoleRepository;
import com.miledock.types.exception.BusinessException;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 编排角色维护事务，向鉴权框架提供当前有效的角色与权限。 */
@Service
@Transactional(readOnly = true)
public class RoleService {
    private final RoleRepository roles;

    /** 构造角色用例。
     * @param roles 角色仓储
     */
    public RoleService(RoleRepository roles) { this.roles = roles; }

    /** 列出角色，包含已停用项以供维护。
     * @return 角色定义列表
     */
    public List<Role> list() { return roles.listRoles(); }

    /** 列出可分配给业务角色的权限目录。
     * @return 可授权的业务权限编码
     */
    public List<String> businessPermissions() { return roles.businessPermissions(); }

    /** 查询某个角色已配置的权限，即使角色已停用仍可查看。
     * @param code 角色编码
     * @return 角色权限编码
     * @throws BusinessException 角色不存在
     */
    public List<String> permissions(String code) {
        requireRole(roles.findRole(code));
        return roles.rolePermissions(code);
    }

    /** 返回登录主体持有的启用角色。
     * @param loginId 认证主体标识
     * @return 当前角色编码
     */
    public List<String> activeRoles(String loginId) { return roles.activeRoles(loginId); }

    /** 合并主体所有启用角色的权限，用于本次访问判定。
     * @param loginId 认证主体标识
     * @return 去重后的权限编码
     */
    public List<String> effectivePermissions(String loginId) { return roles.effectivePermissions(loginId); }

    /** 创建启用的空权限业务角色。
     * @param code 新角色的稳定编码
     * @param name 展示名称
     * @throws BusinessException 编码已被占用
     */
    @Transactional
    public void create(String code, String name) {
        if (roles.createBusinessRole(code, name) == 0) {
            throw new BusinessException("ROLE_EXISTS", "角色编码已存在");
        }
    }

    /** 在同一事务内替换业务角色的全部权限；非法授权会回滚原权限。
     * @param code 业务角色编码
     * @param permissions 新权限集合，空集合表示清空
     * @throws BusinessException 角色缺失、为系统角色，或权限不在业务目录内
     */
    @Transactional
    public void replacePermissions(String code, Set<String> permissions) {
        lockBusinessRole(code);
        roles.clearPermissions(code);
        if (!permissions.isEmpty() && roles.grantBusinessPermissions(code, permissions) != permissions.size()) {
            throw new BusinessException("INVALID_ROLE_PERMISSION", "仅可分配已登记的业务权限");
        }
    }

    /** 启用或停用业务角色，保留成员和权限配置。
     * @param code 角色编码
     * @param enabled 是否启用
     * @throws BusinessException 角色缺失或受保护
     */
    @Transactional
    public void setEnabled(String code, boolean enabled) {
        lockBusinessRole(code);
        roles.setEnabled(code, enabled);
    }

    /** 幂等地给登录主体分配业务角色。
     * @param code 角色编码
     * @param loginId 由认证系统签发的主体标识
     * @throws BusinessException 角色缺失或受保护
     */
    @Transactional
    public void assign(String code, String loginId) {
        lockBusinessRole(code);
        roles.assign(code, loginId);
    }

    /** 幂等地撤销主体与业务角色的关联。
     * @param code 角色编码
     * @param loginId 登录主体标识
     * @throws BusinessException 角色缺失或受保护
     */
    @Transactional
    public void revoke(String code, String loginId) {
        lockBusinessRole(code);
        roles.revoke(code, loginId);
    }

    /** 锁住目标角色再检查维护边界，锁持续到本次写事务结束。
     * @param code 角色编码
     * @throws BusinessException 角色缺失或受保护
     */
    private void lockBusinessRole(String code) { requireRole(roles.lockRole(code)).requireBusiness(); }

    /** 将缺失的查询结果转换为业务异常。
     * @param role 仓储查询结果
     * @return 已找到的角色
     * @throws BusinessException 角色不存在
     */
    private Role requireRole(Role role) {
        if (role == null) throw new BusinessException("ROLE_NOT_FOUND", "角色不存在");
        return role;
    }
}
