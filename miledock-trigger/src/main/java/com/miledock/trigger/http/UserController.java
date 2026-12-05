package com.miledock.trigger.http;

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
    public UserController(UserApplicationService service) { this.service = service; }
    @PostMapping
    public ResponseEntity<UserResponse> create(@Valid @RequestBody CreateUserRequest request) {
        UserResult result = service.create(request.username(), request.displayName());
        return ResponseEntity.created(URI.create("/api/v1/users/" + result.id())).body(response(result));
    }
    @GetMapping("/{id}")
    public UserResponse get(@PathVariable UUID id) { return response(service.get(id)); }
    @PostMapping("/{id}/disable")
    public UserResponse disable(@PathVariable UUID id) { return response(service.disable(id)); }
    private UserResponse response(UserResult r) { return new UserResponse(r.id(), r.username(), r.displayName(), r.status()); }
}
