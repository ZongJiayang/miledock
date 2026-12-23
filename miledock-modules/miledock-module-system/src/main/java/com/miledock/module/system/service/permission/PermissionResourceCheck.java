package com.miledock.module.system.service.permission;

import com.miledock.framework.satoken.config.PermissionCode;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.util.Set;

/** 按环境输出一致性检查报告，阻止存在不安全声明的应用启动。 */
@Component
@ConditionalOnProperty(name = "miledock.permission-check.enabled", havingValue = "true")
@RequiredArgsConstructor
@Slf4j
public class PermissionResourceCheck implements SmartInitializingSingleton {
    private final PermissionResourceScanner scanner;

    @Override
    public void afterSingletonsInstantiated() {
        var report = scanner.scan();
        var admin =
                report.routes().stream().filter(PermissionResourceScanner.Route::admin).toList();
        long permissionRoutes =
                admin.stream().filter(route -> !route.permissions().isEmpty()).count();
        long roleRoutes = admin.stream().filter(route -> !route.roles().isEmpty()).count();
        log.info(
                "权限资源检查 管理端路由={} 权限路由={} 含角色校验路由={} 代码权限={} 数据库权限={}",
                admin.size(),
                permissionRoutes,
                roleRoutes,
                report.codePermissions().size(),
                report.databasePermissions().size());
        warnCodes("缺失权限资源", report.missingResources());
        warnCodes("待确认权限资源", report.unreferencedResources());
        warnCodes("重复权限资源", report.duplicateResources());
        if (!report.invalidCodes().isEmpty())
            log.warn("格式错误的权限标识数 {}", report.invalidCodes().size());
        warnCodes("未使用权限常量", report.unusedConstants());
        warnCodes("未声明权限常量", report.missingConstants());
        warn("缺少管理端鉴权声明", report.missingAuthorization());
        warn("不明确的公开接口配置", report.ambiguousPublic());
        warn("不明确的管理端鉴权声明", report.ambiguousAuthorization());
        if (!report.missingAuthorization().isEmpty()
                || !report.ambiguousPublic().isEmpty()
                || !report.ambiguousAuthorization().isEmpty()) {
            throw new IllegalStateException("存在不安全的接口声明，请查看权限资源检查报告");
        }
    }

    private void warnCodes(String label, Set<String> values) {
        if (!values.isEmpty())
            log.warn(
                    "{} 数量={} 合法标识={}",
                    label,
                    values.size(),
                    values.stream().filter(PermissionCode::isValid).toList());
    }

    private void warn(String label, Set<String> values) {
        if (!values.isEmpty()) {
            var safeValues =
                    values.stream()
                            .map(value -> value.replaceAll("[\\p{Cntrl}\\p{Zl}\\p{Zp}]", "?"))
                            .toList();
            log.warn("{} {}", label, safeValues);
        }
    }
}
