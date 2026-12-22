package com.miledock.trigger.http;

import com.miledock.api.account.AccountApi;
import com.miledock.application.account.AccountService;
import com.miledock.domain.account.AccountSessions;
import com.miledock.types.exception.BusinessException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.time.Duration;
import java.util.Set;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseCookie;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.cors.CorsUtils;

/** 平台用户的同源账号入口，只读取平台 Cookie，不接收后台的 miledock-token。 */
@RestController
@RequestMapping("/platform/v1")
public class AccountController {
    private static final String COOKIE = "miledock-session";
    private static final String CSRF = "X-CSRF-Token";
    private final AccountService accounts;

    /**
     * 注入平台账号用例，无返回内容。
     * @param accounts 独立的平台账号与会话服务
     */
    public AccountController(AccountService accounts) {
        this.accounts = accounts;
    }

    /**
     * 在绑定参数前限制账号接口为同源调用，并禁止浏览器缓存本人资料或凭据。无返回内容。
     * @param request 当前 HTTP 请求，用于核对 Origin 与请求目标
     * @param response 当前响应，用于写入缓存策略
     * @throws BusinessException 非同源请求返回 403
     */
    @ModelAttribute
    public void protect(HttpServletRequest request, HttpServletResponse response) {
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        if (CorsUtils.isCorsRequest(request)) {
            throw new BusinessException("INVALID_ORIGIN", "只允许同源访问平台账号");
        }
    }

    /**
     * 注册平台账号，不自动登录。字段不合法返回 400，非同源返回 403，用户名重复返回 409。
     * @param body JSON 请求体中的用户名、密码和显示名
     * @return HTTP 201，新建的账号资料
     */
    @PostMapping(path = "/accounts", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public AccountApi.Profile register(@Valid @RequestBody AccountApi.Registration body) {
        return profile(accounts.register(body.username(), body.password(), body.displayName()));
    }

    /**
     * 登录并为本设备签发会话。请求错误返回 400，凭据错误或账号停用返回 401，非同源返回 403。
     * @param body JSON 请求体中的平台用户名和密码
     * @param request 当前请求，用于判断 Cookie 是否需要 Secure
     * @param response 当前响应，通过 Set-Cookie 和 X-CSRF-Token 分别交付凭证
     * @return HTTP 200，本人资料，正文不含令牌
     */
    @PostMapping(path = "/sessions", consumes = MediaType.APPLICATION_JSON_VALUE)
    public AccountApi.Profile login(@Valid @RequestBody AccountApi.Login body, HttpServletRequest request,
                                    HttpServletResponse response) {
        var result = accounts.login(body.username(), body.password());
        response.addHeader(HttpHeaders.SET_COOKIE, cookie(request, result.ticket().token(), AccountSessions.LIFETIME));
        response.setHeader(CSRF, result.ticket().csrfToken());
        return profile(result.profile());
    }

    /**
     * 读取登录者本人资料，页面刷新时可重新获取防伪值。无请求体，会话无效返回 401，非同源返回 403。
     * @param token miledock-session Cookie 中的当前设备令牌
     * @param response 当前响应，通过 X-CSRF-Token 响应头返回防伪值
     * @return HTTP 200，本人最新资料
     */
    @GetMapping("/me")
    public AccountApi.Profile me(@CookieValue(name = COOKIE, required = false) String token,
                                 HttpServletResponse response) {
        var result = accounts.current(token);
        response.setHeader(CSRF, result.ticket().csrfToken());
        return profile(result.profile());
    }

    /**
     * 更新本人展示名。资料不合法返回 400，会话无效返回 401，非同源或防伪校验失败返回 403。
     * @param token miledock-session Cookie 中的当前设备令牌
     * @param csrf X-CSRF-Token 请求头中的本会话防伪值
     * @param body JSON 请求体中的新显示名
     * @return HTTP 200，修改后的本人资料
     */
    @PatchMapping(path = "/me", consumes = MediaType.APPLICATION_JSON_VALUE)
    public AccountApi.Profile update(@CookieValue(name = COOKIE, required = false) String token,
                                     @RequestHeader(name = CSRF, required = false) String csrf,
                                     @Valid @RequestBody AccountApi.Update body) {
        return profile(accounts.update(token, csrf, body.displayName()));
    }

    /**
     * 撤销当前会话并清除 Cookie，无请求体。成功返回 HTTP 204，无响应体。
     * 会话无效返回 401，非同源或防伪校验失败返回 403。
     * @param token miledock-session Cookie 中的当前设备令牌
     * @param csrf X-CSRF-Token 请求头中的本会话防伪值
     * @param request 当前请求，用于匹配登录时的 Cookie 安全属性
     * @param response 当前响应，指示浏览器立即删除 Cookie
     */
    @DeleteMapping("/sessions/current")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@CookieValue(name = COOKIE, required = false) String token,
                       @RequestHeader(name = CSRF, required = false) String csrf,
                       HttpServletRequest request, HttpServletResponse response) {
        accounts.logout(token, csrf);
        response.addHeader(HttpHeaders.SET_COOKIE, cookie(request, "", Duration.ZERO));
    }

    /**
     * 限制会话仅在平台路径传输，只有本机 HTTP 调试时允许非 Secure Cookie。
     * @param request 当前请求，提供协议与服务器名称
     * @param value 新会话令牌，退出时为空
     * @param lifetime 有效期，退出时为零
     * @return 可直接写入 Set-Cookie 的值
     */
    private String cookie(HttpServletRequest request, String value, Duration lifetime) {
        boolean local = Set.of("localhost", "127.0.0.1", "[::1]", "::1").contains(request.getServerName());
        return ResponseCookie.from(COOKIE, value).httpOnly(true).secure(request.isSecure() || !local)
            .path("/platform/v1").sameSite("Lax").maxAge(lifetime).build().toString();
    }

    /**
     * 将应用层账号快照转换为平台本人资料协议。
     * @param result 已校验身份的账号资料
     * @return 仅含账号标识、用户名和显示名的响应
     */
    private AccountApi.Profile profile(AccountService.Profile result) {
        return new AccountApi.Profile(result.id(), result.username(), result.displayName());
    }
}
