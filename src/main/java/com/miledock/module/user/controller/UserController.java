package com.miledock.module.user.controller;

import com.miledock.common.pojo.CommonResult;
import com.miledock.common.pojo.PageResult;
import com.miledock.module.user.controller.vo.UserPageReqVO;
import com.miledock.module.user.controller.vo.UserRespVO;
import com.miledock.module.user.controller.vo.UserSaveReqVO;
import com.miledock.module.user.service.UserService;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/users")
public class UserController {
    private final UserService service;

    public UserController(UserService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CommonResult<UserRespVO> create(@Valid @RequestBody UserSaveReqVO request) {
        var user = service.create(request.username(), request.displayName());
        return CommonResult.success(UserRespVO.from(user));
    }

    @GetMapping("/{id}")
    public CommonResult<UserRespVO> get(@PathVariable UUID id) {
        return CommonResult.success(UserRespVO.from(service.getUser(id)));
    }

    @GetMapping("/page")
    public CommonResult<PageResult<UserRespVO>> page(@Valid @ModelAttribute UserPageReqVO request) {
        var page = service.getPage(request.pagination(), request.toQuery());
        return CommonResult.success(page.map(UserRespVO::from));
    }
}
