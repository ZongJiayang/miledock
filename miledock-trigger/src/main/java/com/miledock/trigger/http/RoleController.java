package com.miledock.trigger.http;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.miledock.api.rbac.RoleApi;
import com.miledock.application.rbac.RoleService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/** 角色维护入口。所有接口要求 rbac:manage，未登录返回 401，缺少权限或试图修改系统角色返回 403。 */
@RestController
@SaCheckPermission("rbac:manage")
@RequestMapping("/api/v1/roles")
public class RoleController {
    private final RoleService roles;

    /** 注入角色用例。
     * @param roles 角色管理服务
     */
    public RoleController(RoleService roles) { this.roles = roles; }

    /** 列出系统和业务角色，供管理端查看类型与状态，无需请求体。
     * @return HTTP 200，角色摘要列表
     */
    @GetMapping
    public List<RoleApi.Summary> list() {
        return roles.list().stream().map(r -> new RoleApi.Summary(r.code(), r.name(), r.kind().name(), r.enabled())).toList();
    }

    /** 创建默认启用的业务角色，成功返回 201，无响应体；编码重复返回 409。
     * @param request 请求体中的唯一编码与展示名称
     */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public void create(@Valid @RequestBody RoleApi.Create request) {
        roles.create(request.code(), request.name());
    }

    /** 查询业务角色可选权限，无需请求体。
     * @return HTTP 200，可分配的权限编码
     */
    @GetMapping("/business-permissions")
    public List<String> businessPermissions() { return roles.businessPermissions(); }

    /** 查看角色已配置的权限，无需请求体；角色不存在返回 404。
     * @param code 路径中的角色编码
     * @return HTTP 200，权限编码列表
     */
    @GetMapping("/{code}/permissions")
    public List<String> permissions(@PathVariable String code) { return roles.permissions(code); }

    /** 替换业务角色权限，成功返回 204，无响应体；非法权限返回 400，角色不存在返回 404。
     * @param code 路径中的业务角色编码
     * @param request 请求体中的完整权限集合
     */
    @PutMapping("/{code}/permissions")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void replacePermissions(@PathVariable String code, @Valid @RequestBody RoleApi.Grants request) {
        roles.replacePermissions(code, request.permissions());
    }

    /** 切换角色状态，成功返回 204，无响应体；角色不存在返回 404。
     * @param code 路径中的业务角色编码
     * @param request 请求体中的目标启用状态
     */
    @PutMapping("/{code}/state")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void setEnabled(@PathVariable String code, @Valid @RequestBody RoleApi.State request) {
        roles.setEnabled(code, request.enabled());
    }

    /** 将业务角色分配给登录主体，无需请求体。成功返回 204，无响应体；角色不存在返回 404。
     * @param code 路径中的业务角色编码
     * @param loginId 路径中的认证主体标识
     */
    @PutMapping("/{code}/members/{loginId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void assign(@PathVariable String code, @PathVariable @NotBlank @Size(max = 128) String loginId) {
        roles.assign(code, loginId);
    }

    /** 撤销主体的业务角色，无需请求体。成功返回 204，无响应体；角色不存在返回 404。
     * @param code 路径中的业务角色编码
     * @param loginId 路径中的认证主体标识
     */
    @DeleteMapping("/{code}/members/{loginId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revoke(@PathVariable String code, @PathVariable @NotBlank @Size(max = 128) String loginId) {
        roles.revoke(code, loginId);
    }
}
