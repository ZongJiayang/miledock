package com.miledock.trigger.http;

import cn.dev33.satoken.annotation.SaCheckPermission;
import com.miledock.api.identity.*;
import com.miledock.application.identity.*;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.net.URI;
import java.util.UUID;

/** 业务用户资料的 HTTP 入口，将创建、查询和禁用请求交给应用服务。 */
@RestController
@RequestMapping("/api/v1/users")
public class UserController {
    private final UserApplicationService service;
    /**
     * 将用户资料请求交给应用服务处理。
     * @param service 管理业务用户资料的应用服务
     */
    public UserController(UserApplicationService service) { this.service = service; }
    /**
     * 创建默认启用的业务用户资料。参数校验失败时返回 400，用户名已存在时返回 409。
     * @param request 请求体中的唯一用户名与显示名称
     * @return HTTP 201，响应体为新用户资料，Location 响应头指向该用户的查询地址
     */
    @SaCheckPermission("user:create")
    @PostMapping
    public ResponseEntity<UserResponse> create(@Valid @RequestBody CreateUserRequest request) {
        UserResult result = service.create(request.username(), request.displayName());
        return ResponseEntity.created(URI.create("/api/v1/users/" + result.id())).body(response(result));
    }
    /**
     * 查询指定用户当前的资料和状态。无需请求体，用户不存在时返回 404。
     * @param id 路径中的业务用户 UUID
     * @return HTTP 200，响应体为查询到的用户资料
     */
    @SaCheckPermission("user:read")
    @GetMapping("/{id}")
    public UserResponse get(@PathVariable UUID id) { return response(service.get(id)); }
    /**
     * 禁用业务用户资料。无需请求体，用户不存在时返回 404，并发版本冲突时返回 409。
     * @param id 路径中待禁用用户的 UUID
     * @return HTTP 200，响应体为状态已禁用的用户资料
     */
    @SaCheckPermission("user:disable")
    @PostMapping("/{id}/disable")
    public UserResponse disable(@PathVariable UUID id) { return response(service.disable(id)); }
    /**
     * 将应用层快照转换为对外协议中的用户资料。
     * @param r 本次用例返回的资料快照
     * @return 包含标识、用户名、显示名称和业务状态的响应
     */
    private UserResponse response(UserResult r) { return new UserResponse(r.id(), r.username(), r.displayName(), r.status()); }
}
