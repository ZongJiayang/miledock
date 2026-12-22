package com.miledock.domain.rbac;

import java.util.List;
import java.util.Set;

/** 角色存储契约，授权的多步更新由应用服务在同一事务中完成。 */
public interface RoleRepository {
    List<Role> listRoles();
    Role findRole(String code);
    Role lockRole(String code);
    int createBusinessRole(String code, String name);
    void setEnabled(String code, boolean enabled);
    List<String> businessPermissions();
    List<String> rolePermissions(String code);
    void clearPermissions(String code);
    int grantBusinessPermissions(String code, Set<String> permissions);
    void assign(String code, String loginId);
    void revoke(String code, String loginId);
    List<String> activeRoles(String loginId);
    List<String> effectivePermissions(String loginId);
}
