package com.miledock.module.system.service.permission;

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.annotation.SaCheckOr;
import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaCheckRole;
import cn.dev33.satoken.annotation.SaIgnore;
import cn.dev33.satoken.strategy.SaAnnotationStrategy;
import cn.dev33.satoken.util.SaFoxUtil;

import com.miledock.framework.satoken.config.PermissionCode;
import com.miledock.module.system.dal.mapper.MenuMapper;

import io.swagger.v3.oas.annotations.Operation;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.ClassPathScanningCandidateComponentProvider;
import org.springframework.core.type.filter.RegexPatternTypeFilter;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.ClassUtils;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.lang.annotation.Annotation;
import java.lang.reflect.AnnotatedElement;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** 对照 MVC 路由、模块权限常量和菜单资源，只读检查。 */
@Service
public class PermissionResourceScanner {
    private static final SaAnnotationStrategy STRATEGY = SaAnnotationStrategy.instance;
    private static final Pattern CONSTANT_CLASS =
            Pattern.compile(
                    "com\\.miledock\\.module\\..+\\.constant\\.permission\\.\\w+Permissions");
    private static final Pattern LITERAL_PUBLIC_PATH = Pattern.compile("/[a-zA-Z0-9/_-]+");

    private final RequestMappingHandlerMapping mappings;
    private final MenuMapper menus;
    private final Set<String> publicPaths;

    public PermissionResourceScanner(
            @Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping mappings,
            MenuMapper menus,
            @Value("${miledock.permit}") String[] publicPaths) {
        this.mappings = mappings;
        this.menus = menus;
        this.publicPaths = Set.copyOf(Arrays.asList(publicPaths));
    }

    @Transactional(readOnly = true)
    public Report scan() {
        var routes = new ArrayList<Route>();
        var missingAuthorization = new TreeSet<String>();
        var ambiguousPublic = new TreeSet<String>();
        var ambiguousAuthorization = new TreeSet<String>();
        var codePermissions = new TreeSet<String>();
        var unseenPublicPaths = new TreeSet<>(publicPaths);
        for (var entry : mappings.getHandlerMethods().entrySet()) {
            var mapping = entry.getKey();
            var handler = entry.getValue();
            var method = handler.getMethod();
            var declaringClass = method.getDeclaringClass();
            boolean ignored = STRATEGY.isAnnotationPresent.apply(method, SaIgnore.class);
            var rules =
                    ignored ? List.<Rules>of() : List.of(rulesAt(declaringClass), rulesAt(method));
            boolean annotated =
                    STRATEGY.annotationHandlerMap.keySet().stream()
                            .anyMatch(
                                    type ->
                                            annotation(method, type) != null
                                                    || annotation(declaringClass, type) != null);

            var permissions = new TreeSet<String>();
            var roles = new TreeSet<String>();
            for (var rule : rules) {
                if (rule.permission() != null) {
                    permissions.addAll(Arrays.asList(rule.permission().value()));
                    for (String alternative : rule.permission().orRole()) {
                        roles.addAll(Arrays.asList(SaFoxUtil.convertStringToArray(alternative)));
                    }
                }
                if (rule.role() != null) roles.addAll(Arrays.asList(rule.role().value()));
            }
            var verbs =
                    mapping.getMethodsCondition().getMethods().stream()
                            .map(RequestMethod::name)
                            .sorted()
                            .toList();
            if (verbs.isEmpty()) verbs = List.of("ANY");
            var operation = handler.getMethodAnnotation(Operation.class);
            String summary =
                    operation == null || operation.summary().isBlank()
                            ? method.getName()
                            : operation.summary();
            String controller = handler.getBeanType().getName();
            String module = moduleOf(controller);
            for (String path : mapping.getPatternValues()) {
                boolean admin = inNamespace(path, "/admin-api");
                if (!admin && !inNamespace(path, "/client-api") && !inNamespace(path, "/open-api"))
                    continue;
                boolean permit =
                        publicPaths.contains(path) && LITERAL_PUBLIC_PATH.matcher(path).matches();
                boolean isPublic = permit && (ignored || !annotated);
                String routeId = String.join(",", verbs) + " " + path;
                if (permit) unseenPublicPaths.remove(path);
                if ((permit && (admin || annotated))
                        || (ignored && (admin || !permit || annotated)))
                    ambiguousPublic.add(routeId);
                if (admin && (ignored || permissions.isEmpty())) missingAuthorization.add(routeId);
                if (admin && rules.stream().anyMatch(Rules::ambiguous))
                    ambiguousAuthorization.add(routeId);
                codePermissions.addAll(permissions);
                routes.add(
                        new Route(
                                controller,
                                method.getName(),
                                verbs,
                                path,
                                summary,
                                module,
                                rules,
                                Set.copyOf(permissions),
                                Set.copyOf(roles),
                                isPublic,
                                admin));
            }
        }
        unseenPublicPaths.forEach(path -> ambiguousPublic.add("无对应业务路由的放行配置 " + path));
        var constants = constants();
        var definedCodes = new TreeSet<>(codePermissions);
        definedCodes.addAll(constants);
        var database = new TreeMap<String, Long>();
        menus.selectPermissionCodes().forEach(code -> database.merge(code, 1L, Long::sum));
        var invalid = new TreeSet<>(definedCodes);
        invalid.addAll(database.keySet());
        invalid.removeIf(PermissionCode::isValid);
        var duplicates =
                database.entrySet().stream()
                        .filter(entry -> entry.getValue() > 1)
                        .map(Map.Entry::getKey)
                        .collect(Collectors.toCollection(TreeSet::new));
        routes.sort(
                java.util.Comparator.comparing(Route::path)
                        .thenComparing(route -> route.methods().toString()));
        return new Report(
                List.copyOf(routes),
                codePermissions,
                database.keySet(),
                difference(definedCodes, database.keySet()),
                difference(database.keySet(), codePermissions),
                duplicates,
                invalid,
                difference(constants, codePermissions),
                difference(codePermissions, constants),
                missingAuthorization,
                ambiguousPublic,
                ambiguousAuthorization);
    }

    private static Rules rulesAt(AnnotatedElement element) {
        var or = (SaCheckOr) annotation(element, SaCheckOr.class);
        var appended =
                or == null
                        ? Set.<Class<? extends Annotation>>of()
                        : Set.copyOf(Arrays.asList(or.append()));
        var permission =
                appended.contains(SaCheckPermission.class)
                        ? null
                        : (SaCheckPermission) annotation(element, SaCheckPermission.class);
        var role =
                appended.contains(SaCheckRole.class)
                        ? null
                        : (SaCheckRole) annotation(element, SaCheckRole.class);
        var login =
                appended.contains(SaCheckLogin.class)
                        ? null
                        : (SaCheckLogin) annotation(element, SaCheckLogin.class);
        return new Rules(permission, role, login, or != null);
    }

    private static Annotation annotation(AnnotatedElement element, Class<?> type) {
        return STRATEGY.getAnnotation.apply(element, type.asSubclass(Annotation.class));
    }

    private static boolean inNamespace(String path, String namespace) {
        return path.equals(namespace) || path.startsWith(namespace + "/");
    }

    private static String moduleOf(String controller) {
        String prefix = "com.miledock.module.";
        if (!controller.startsWith(prefix)) return "";
        return controller.substring(prefix.length()).split("\\.", 2)[0];
    }

    private static Set<String> constants() {
        var scanner = new ClassPathScanningCandidateComponentProvider(false);
        scanner.addIncludeFilter(new RegexPatternTypeFilter(CONSTANT_CLASS));
        var codes = new TreeSet<String>();
        for (var candidate : scanner.findCandidateComponents("com.miledock.module")) {
            var type =
                    ClassUtils.resolveClassName(
                            candidate.getBeanClassName(),
                            PermissionResourceScanner.class.getClassLoader());
            for (var field : type.getDeclaredFields()) {
                int modifiers = field.getModifiers();
                if (field.getType() != String.class
                        || !Modifier.isPublic(modifiers)
                        || !Modifier.isStatic(modifiers)
                        || !Modifier.isFinal(modifiers)) continue;
                try {
                    codes.add((String) field.get(null));
                } catch (IllegalAccessException e) {
                    throw new IllegalStateException("无法读取权限常量 " + field, e);
                }
            }
        }
        return codes;
    }

    private static Set<String> difference(Set<String> left, Set<String> right) {
        var result = new TreeSet<>(left);
        result.removeAll(right);
        return result;
    }

    /** Sa-Token 对类、方法分别处理，各自保留原生 AND、OR、登录域及角色备选配置。 */
    public record Rules(
            SaCheckPermission permission, SaCheckRole role, SaCheckLogin login, boolean checkOr) {
        boolean ambiguous() {
            return checkOr
                    || (permission != null
                            && (permission.orRole().length > 0
                                    || permission.value().length == 0
                                    || Arrays.stream(permission.value())
                                            .anyMatch(code -> !PermissionCode.isValid(code))))
                    || (role != null
                            && (role.value().length == 0
                                    || Arrays.stream(role.value()).anyMatch(String::isBlank)));
        }
    }

    /** 每条实际注册的路径及其 HTTP 映射和生效的鉴权声明。 */
    public record Route(
            String controller,
            String method,
            List<String> methods,
            String path,
            String summary,
            String module,
            List<Rules> rules,
            Set<String> permissions,
            Set<String> roles,
            boolean publicRoute,
            boolean admin) {}

    /** 权限资源与接口声明的只读差异。 */
    public record Report(
            List<Route> routes,
            Set<String> codePermissions,
            Set<String> databasePermissions,
            Set<String> missingResources,
            Set<String> unreferencedResources,
            Set<String> duplicateResources,
            Set<String> invalidCodes,
            Set<String> unusedConstants,
            Set<String> missingConstants,
            Set<String> missingAuthorization,
            Set<String> ambiguousPublic,
            Set<String> ambiguousAuthorization) {}
}
