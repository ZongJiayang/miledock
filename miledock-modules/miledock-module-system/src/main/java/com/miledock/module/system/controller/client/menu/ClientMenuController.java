package com.miledock.module.system.controller.client.menu;

import static com.miledock.framework.common.result.CommonResult.success;

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.stp.StpUtil;
import com.miledock.framework.common.result.CommonResult;
import com.miledock.module.system.controller.admin.menu.vo.MenuRespVO;
import com.miledock.module.system.service.menu.MenuService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** 当前登录用户的工作台菜单树（顶部导航、账号菜单与应用中心侧栏）。 */
@RestController
@RequestMapping("/clientApi/system/menu")
@Tag(name = "当前用户菜单")
@RequiredArgsConstructor
public class ClientMenuController {
    private final MenuService menus;

    @GetMapping("/getMyMenuTree")
    @Operation(summary = "查询当前用户菜单树")
    @SaCheckLogin
    public CommonResult<List<MenuRespVO>> getMyMenuTree() {
        return success(menus.treeByLoginId(StpUtil.getLoginIdAsLong()));
    }
}
