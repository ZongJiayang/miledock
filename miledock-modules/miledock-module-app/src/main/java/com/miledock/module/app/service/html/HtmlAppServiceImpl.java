package com.miledock.module.app.service.html;

import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.HTTP_403;
import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.HTTP_404;
import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.HTTP_413;
import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.HTTP_500;
import static com.miledock.framework.common.util.ServiceExceptionUtil.exception;
import static com.miledock.framework.common.util.ServiceExceptionUtil.require;

import com.miledock.framework.common.exception.ErrorCode;
import com.miledock.framework.common.model.CurrentUser;
import com.miledock.module.app.controller.client.html.vo.HtmlAppRespVO;
import com.miledock.module.app.dal.mapper.HtmlAppMapper;
import com.miledock.module.system.api.permission.PermissionApi;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

/** 校验并保存用户上传的 HTML，所有读取均限制在当前用户的作品范围内。 */
@Service
@RequiredArgsConstructor
public class HtmlAppServiceImpl implements HtmlAppService {
    private static final ErrorCode INVALID_NAME = new ErrorCode(400, "请选择有效的 HTML、含 index.html 的文件夹或 ZIP");
    private static final ErrorCode INVALID_CENTER_APP = new ErrorCode(400, "请同时提供有效的应用中心编码和应用名称");
    private static final Pattern CENTER_CODE = Pattern.compile("[A-Za-z0-9][A-Za-z0-9_-]{0,63}");
    private static final Pattern INVALID_APP_NAME_CHARS = Pattern.compile("[<>\\p{Cc}\\p{Cf}]");
    private static final ErrorCode INVALID_SOURCE = new ErrorCode(400, "请上传非空的 UTF-8 HTML 文件");
    private static final Pattern INVALID_CHARS = Pattern.compile("[/\\\\\\p{Cc}\\p{Cf}]");

    private final CurrentUser currentUser;
    private final PermissionApi permissions;
    private final HtmlAppMapper apps;
    private final JsonMapper json;

    @Override
    @Transactional
    public HtmlAppRespVO upload(List<MultipartFile> files, String centerCode, String name) {
        long ownerId = ownerId();
        require(!files.isEmpty(), INVALID_NAME);
        if (centerCode != null || name != null) {
            require(centerCode != null && CENTER_CODE.matcher(centerCode).matches(), INVALID_CENTER_APP);
            require(name != null && !name.isBlank() && name.codePointCount(0, name.length()) <= 128
                    && !INVALID_APP_NAME_CHARS.matcher(name).find(), INVALID_CENTER_APP);
        }
        MultipartFile first = files.getFirst();
        String firstPath = first.getOriginalFilename();
        require(firstPath != null, INVALID_NAME);
        int separator = firstPath.indexOf('/');
        boolean folder = files.size() > 1 || separator >= 0;
        boolean zip = !folder && firstPath.toLowerCase(Locale.ROOT).endsWith(".zip");
        String fileName = folder && separator >= 0 ? firstPath.substring(0, separator) : firstPath;
        int extensionStart = fileName.lastIndexOf('.');
        require(folder || zip || (extensionStart > 0
                && (fileName.toLowerCase(Locale.ROOT).endsWith(".html")
                || fileName.toLowerCase(Locale.ROOT).endsWith(".htm"))), INVALID_NAME);
        String baseName = (folder ? fileName : fileName.substring(0, extensionStart)).strip();
        require(!baseName.isEmpty() && baseName.codePointCount(0, baseName.length()) <= 128
                && fileName.codePointCount(0, fileName.length()) <= 255
                && !INVALID_CHARS.matcher(fileName).find(), INVALID_NAME);
        String appName = name == null ? baseName : name.strip();

        HtmlAppRespVO saved;
        String appCode = UUID.randomUUID().toString();
        if (folder || zip) {
            HtmlSitePackage site = HtmlSitePackage.read(files, zip);
            saved = apps.save(ownerId, appCode, centerCode, appName, fileName, decodeSource(site.entry()),
                    json.writeValueAsString(site.encodedAssets()), site.size());
        } else {
            require(first.getSize() <= HtmlSitePackage.MAX_BYTES, HTTP_413);
            saved = apps.save(ownerId, appCode, centerCode, appName, fileName, readSource(first), null, null);
        }
        // 同一账号已有停用作品时，数据库拒绝替换且不返回记录。
        require(saved != null, HTTP_403);
        return saved;
    }

    @Override
    public List<HtmlAppRespVO> list() {
        return apps.listByOwner(ownerId());
    }

    /**
     * 校验已缓存的应用仍可运行，并提供最新版本用于选择本机正文或重新下载。
     * 仅执行当前账号范围内的查询，不更新应用。
     *
     * @param appCode 网页应用编码
     * @return 可运行应用的最新摘要
     * @throws com.miledock.framework.common.exception.ServiceException 账号无效或应用不可访问
     */
    @Override
    public HtmlAppRespVO summary(String appCode) {
        HtmlAppRespVO app = apps.findSummaryByOwnerAndCode(ownerId(), appCode);
        require(app != null, HTTP_404);
        return app;
    }

    @Override
    public HtmlAppRespVO get(String appCode) {
        HtmlAppRespVO app = apps.findByOwnerAndCode(ownerId(), appCode);
        require(app != null, HTTP_404);
        return app;
    }

    private long ownerId() {
        // 平台用户登录 ID 为正数，拒绝将其他业务身份的登录 ID 当成作品所有者。
        Long userId = currentUser.id();
        require(userId != null && userId > 0 && permissions.isEnabledUser(userId), HTTP_403);
        return userId;
    }

    private String readSource(MultipartFile file) {
        try {
            return decodeSource(file.getBytes());
        } catch (IOException ex) {
            throw exception(HTTP_500);
        }
    }

    private String decodeSource(byte[] bytes) {
        try {
            String source = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
            require(source.indexOf('\0') < 0 && !source.substring(source.startsWith("\uFEFF") ? 1 : 0).isBlank(),
                    INVALID_SOURCE);
            return source;
        } catch (CharacterCodingException ex) {
            throw exception(INVALID_SOURCE);
        }
    }
}
