package com.miledock.module.app.service.defaulttag;

import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.HTTP_404;
import static com.miledock.framework.common.util.ServiceExceptionUtil.exception;
import static com.miledock.framework.common.util.ServiceExceptionUtil.require;

import com.miledock.framework.common.exception.ErrorCode;
import com.miledock.framework.common.model.CurrentUser;
import com.miledock.module.app.controller.admin.defaulttag.vo.DefaultTagCreateReqVO;
import com.miledock.module.app.controller.admin.defaulttag.vo.DefaultTagImportReqVO;
import com.miledock.module.app.controller.admin.defaulttag.vo.DefaultTagImportRespVO;
import com.miledock.module.app.controller.admin.defaulttag.vo.DefaultTagRespVO;
import com.miledock.module.app.controller.admin.defaulttag.vo.DefaultTagUpdateReqVO;
import com.miledock.module.app.controller.admin.defaulttag.vo.DefaultTagUpdateStatusReqVO;
import com.miledock.module.app.dal.mapper.DefaultTagMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** 校验并保存默认标签，保证网址、图标与底色可安全用于桌面图标展示。 */
@Service
@RequiredArgsConstructor
public class DefaultTagServiceImpl implements DefaultTagService {
    private static final ErrorCode INVALID_NAME = new ErrorCode(400, "默认标签名称需为 1 到 40 个字符");
    private static final ErrorCode INVALID_URL = new ErrorCode(400, "请输入有效的 http 或 https 网址");
    private static final ErrorCode INVALID_ICON = new ErrorCode(400, "图标需为 http(s) 图片地址或不超过 120KB 的图片数据");
    private static final ErrorCode INVALID_COLOR = new ErrorCode(400, "图标底色需为 #RRGGBB 格式");
    private static final ErrorCode INVALID_GROUP = new ErrorCode(400, "分组名称需为 1 到 20 个字符");
    private static final ErrorCode INVALID_SORT = new ErrorCode(400, "排序值需为 0 到 9999 的整数");
    private static final ErrorCode DUPLICATE_URL = new ErrorCode(409, "该网址已存在于默认标签中");
    private static final Pattern INVALID_NAME_CHARS = Pattern.compile("[<>\\p{Cc}\\p{Cf}]");
    private static final Pattern ICON_URL = Pattern.compile("https?://[^\\s\"'<>]+", Pattern.CASE_INSENSITIVE);
    private static final Pattern ICON_DATA =
            Pattern.compile("data:image/(?:png|jpeg|jpg|webp|gif|svg\\+xml);base64,[A-Za-z0-9+/]+={0,2}");
    private static final Pattern COLOR = Pattern.compile("#[0-9a-fA-F]{6}");

    private final DefaultTagMapper tags;
    private final CurrentUser currentUser;

    @Override
    public List<DefaultTagRespVO> list() {
        return tags.listAll();
    }

    @Override
    public List<DefaultTagRespVO> listEnabled() {
        return tags.listEnabled();
    }

    @Override
    @Transactional
    public DefaultTagRespVO create(DefaultTagCreateReqVO request) {
        Prepared prepared = prepare(request.name(), request.url(), request.icon(), request.color(),
                request.groupName(), request.sort(), request.visible());
        require(tags.countByUrl(prepared.url(), null) == 0, DUPLICATE_URL);
        return tags.create(prepared.name(), prepared.url(), prepared.icon(), prepared.color(), prepared.groupName(),
                prepared.sort(), prepared.visible(), operator());
    }

    @Override
    @Transactional
    public void update(DefaultTagUpdateReqVO request) {
        DefaultTagRespVO existing = tags.findById(request.id());
        require(existing != null, HTTP_404);
        // 未传是否展示时保留原值，避免旧客户端编辑后意外改动展示开关。
        Boolean visible = request.visible() == null ? existing.visible() : request.visible();
        Prepared prepared = prepare(request.name(), request.url(), request.icon(), request.color(),
                request.groupName(), request.sort(), visible);
        require(tags.countByUrl(prepared.url(), request.id()) == 0, DUPLICATE_URL);
        require(tags.update(request.id(), prepared.name(), prepared.url(), prepared.icon(), prepared.color(),
                prepared.groupName(), prepared.sort(), prepared.visible(), operator()) > 0, HTTP_404);
    }

    @Override
    @Transactional
    public void updateStatus(DefaultTagUpdateStatusReqVO request) {
        require(tags.findById(request.id()) != null, HTTP_404);
        require(tags.updateStatus(request.id(), request.status().name(), operator()) > 0, HTTP_404);
    }

    @Override
    @Transactional
    public void delete(long id) {
        require(tags.findById(id) != null, HTTP_404);
        require(tags.delete(id, operator()) > 0, HTTP_404);
    }

    @Override
    @Transactional
    public DefaultTagImportRespVO importTags(DefaultTagImportReqVO request) {
        String operator = operator();
        int created = 0;
        int skipped = 0;
        Set<String> seen = new HashSet<>();
        for (DefaultTagCreateReqVO item : request.tags()) {
            Prepared prepared = prepare(item.name(), item.url(), item.icon(), item.color(), item.groupName(),
                    item.sort(), item.visible());
            // 批次内重复与库中已有网址均跳过，保证重复导入不会产生重复默认标签。
            if (!seen.add(prepared.url()) || tags.countByUrl(prepared.url(), null) > 0) {
                skipped++;
                continue;
            }
            tags.create(prepared.name(), prepared.url(), prepared.icon(), prepared.color(), prepared.groupName(),
                    prepared.sort(), prepared.visible(), operator);
            created++;
        }
        return new DefaultTagImportRespVO(created, skipped);
    }

    /** 统一校验并规范化标签字段，存储前去除首尾空白并将空图标、底色、分组存为空值。 */
    private Prepared prepare(String rawName, String rawUrl, String rawIcon, String rawColor, String rawGroup,
                             Integer rawSort, Boolean rawVisible) {
        String name = rawName == null ? "" : rawName.strip().replaceAll("\\s+", " ");
        require(!name.isEmpty() && name.codePointCount(0, name.length()) <= 40
                && !INVALID_NAME_CHARS.matcher(name).find(), INVALID_NAME);
        String url = normalizeUrl(rawUrl);
        String icon = normalizeIcon(rawIcon);
        String color = normalizeColor(rawColor);
        String groupName = normalizeGroup(rawGroup);
        int sort = rawSort == null ? 0 : rawSort;
        require(sort >= 0 && sort <= 9999, INVALID_SORT);
        // 是否展示未指定时默认展示，保持与历史默认标签一致的行为。
        boolean visible = rawVisible == null || rawVisible;
        return new Prepared(name, url, icon, color, groupName, sort, visible);
    }

    /** 校验分组名称：可为空，非空时合并空白并限制 20 个字符，桌面初始化时分组会生成同名文件夹。 */
    private String normalizeGroup(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        String value = raw.strip().replaceAll("\\s+", " ");
        require(!value.isEmpty() && value.codePointCount(0, value.length()) <= 20
                && !INVALID_NAME_CHARS.matcher(value).find(), INVALID_GROUP);
        return value;
    }

    /** 规范化网址：仅允许 http(s)，统一小写主机、去掉根路径末尾斜杠与锚点，便于判重。 */
    private String normalizeUrl(String raw) {
        String value = raw == null ? "" : raw.strip();
        require(!value.isEmpty() && value.length() <= 500, INVALID_URL);
        URI uri;
        try {
            uri = new URI(value);
        } catch (URISyntaxException cause) {
            throw exception(INVALID_URL);
        }
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
        require(("http".equals(scheme) || "https".equals(scheme)) && !host.isEmpty(), INVALID_URL);
        String path = uri.getRawPath() == null ? "" : uri.getRawPath();
        if ("/".equals(path)) {
            path = "";
        }
        int port = uri.getPort();
        String normalized = scheme + "://" + host + (port > 0 ? ":" + port : "") + path
                + (uri.getRawQuery() == null ? "" : "?" + uri.getRawQuery());
        require(normalized.length() <= 500, INVALID_URL);
        return normalized;
    }

    /** 校验图标：可为空、http(s) 图片地址，或不超过 120000 字符的 Base64 图片 Data URL。 */
    private String normalizeIcon(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        String value = raw.strip();
        if (value.length() <= 500 && ICON_URL.matcher(value).matches()) {
            return value;
        }
        require(value.length() <= 120000 && ICON_DATA.matcher(value).matches(), INVALID_ICON);
        return value;
    }

    /** 校验底色：可为空或六位十六进制颜色。 */
    private String normalizeColor(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        String value = raw.strip();
        require(COLOR.matcher(value).matches(), INVALID_COLOR);
        return value;
    }

    private String operator() {
        Long id = currentUser.id();
        return id == null ? "system" : id.toString();
    }

    private record Prepared(String name, String url, String icon, String color, String groupName, int sort,
                            boolean visible) {}
}
