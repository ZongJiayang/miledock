package com.miledock.module.gallery.service.asset;

import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.HTTP_404;
import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.HTTP_500;
import static com.miledock.framework.common.util.ServiceExceptionUtil.exception;
import static com.miledock.framework.common.util.ServiceExceptionUtil.require;

import com.miledock.framework.common.exception.ErrorCode;
import com.miledock.framework.common.page.PageResult;
import com.miledock.module.gallery.controller.client.asset.vo.GalleryAssetListReqVO;
import com.miledock.module.gallery.controller.client.asset.vo.GalleryAssetRespVO;
import com.miledock.module.gallery.controller.client.asset.vo.GalleryAssetUpdateReqVO;
import com.miledock.module.gallery.controller.client.reference.vo.GalleryReferenceRespVO;
import com.miledock.module.gallery.dal.mapper.GalleryAssetMapper;
import com.miledock.module.gallery.dal.mapper.GalleryFolderMapper;
import com.miledock.module.gallery.dal.mapper.GalleryReferenceMapper;
import com.miledock.module.gallery.service.image.DetectedImage;
import com.miledock.module.gallery.service.image.GalleryImageInspector;
import com.miledock.module.gallery.service.storage.GalleryStorage;
import com.miledock.module.gallery.service.support.GalleryOwner;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** 图库素材服务：上传时校验真实图片格式并落盘，删除前检查素材引用。 */
@Service
@RequiredArgsConstructor
public class GalleryAssetServiceImpl implements GalleryAssetService {
    private static final int MAX_FILES = 10;
    private static final long MAX_FILE_BYTES = 10L * 1024 * 1024;
    private static final long MAX_THUMBNAIL_BYTES = 2L * 1024 * 1024;
    private static final int MAX_NAME_LENGTH = 128;
    private static final Pattern INVALID_NAME_CHARS = Pattern.compile("[<>\\p{Cc}\\p{Cf}]");
    private static final Pattern CATEGORY_CODE = Pattern.compile("[a-z0-9_-]{1,32}");
    private static final Set<String> RESERVED_CATEGORIES = Set.of("all", "uncategorized");
    private static final Set<String> FILE_TYPES = Set.of("PNG", "JPEG", "WEBP", "GIF", "SVG");
    private static final Set<String> SORTS = Set.of("newest", "oldest", "name");
    private static final ErrorCode INVALID_UPLOAD = new ErrorCode(400, "请选择有效的 PNG、JPG、WEBP、GIF 或 SVG 图片");
    private static final ErrorCode INVALID_NAME = new ErrorCode(400, "素材名称需为 1 到 128 个字符");
    private static final ErrorCode INVALID_CATEGORY = new ErrorCode(400, "素材分类编码不合法，最多同时选择 8 个分类");
    private static final ErrorCode TOO_MANY_FILES = new ErrorCode(400, "单次最多上传 10 张图片");
    private static final ErrorCode FILE_TOO_LARGE = new ErrorCode(413, "单张图片不能超过 10 MiB");
    private static final ErrorCode THUMBNAIL_TOO_LARGE = new ErrorCode(413, "缩略图不能超过 2 MiB");
    private static final ErrorCode FOLDER_NOT_FOUND = new ErrorCode(404, "文件夹不存在");
    private static final ErrorCode SOURCE_NOT_FOUND = new ErrorCode(404, "原图不存在");
    private static final ErrorCode INVALID_FILE_TYPE = new ErrorCode(400, "图片格式筛选值不合法");

    private final GalleryOwner owner;
    private final GalleryAssetMapper assets;
    private final GalleryFolderMapper folders;
    private final GalleryReferenceMapper references;
    private final GalleryImageInspector inspector;
    private final GalleryStorage storage;

    @Override
    public PageResult<GalleryAssetRespVO> list(GalleryAssetListReqVO request) {
        long ownerId = owner.requireOwnerId();
        String keyword = normalizeKeyword(request.getKeyword());
        String fileType = normalizeFileType(request.getFileType());
        String sort = normalizeSort(request.getSort());
        String category = request.getCategory() == null ? "" : request.getCategory().strip();
        boolean uncategorized = "uncategorized".equals(category);
        String categoryJson = null;
        if (!uncategorized && !category.isEmpty() && !"all".equals(category)) {
            require(CATEGORY_CODE.matcher(category).matches() && !RESERVED_CATEGORIES.contains(category),
                    INVALID_FILE_TYPE);
            categoryJson = "[\"" + category + "\"]";
        }
        long pageNo = Math.max(1, request.getPageNo());
        long pageSize = Math.min(100, Math.max(1, request.getPageSize()));
        long total = assets.count(ownerId, keyword, fileType, request.getFolderId(), categoryJson, uncategorized);
        long offset = (pageNo - 1) * pageSize;
        List<GalleryAssetRespVO> list = total == 0 ? List.of()
                : assets.list(ownerId, keyword, fileType, request.getFolderId(), categoryJson, uncategorized,
                        sort, offset, pageSize).stream().map(this::toResp).toList();
        return new PageResult<>(list, total);
    }

    @Override
    public GalleryAssetRespVO get(long id) {
        long ownerId = owner.requireOwnerId();
        GalleryAssetRow row = assets.findById(ownerId, id);
        require(row != null, HTTP_404);
        return toResp(row);
    }

    @Override
    @Transactional
    public List<GalleryAssetRespVO> upload(List<MultipartFile> files, List<MultipartFile> thumbnails,
                                          List<String> categoryCodes, Long folderId, Long sourceAssetId) {
        long ownerId = owner.requireOwnerId();
        require(files != null && !files.isEmpty(), INVALID_UPLOAD);
        require(files.size() <= MAX_FILES, TOO_MANY_FILES);
        if (folderId != null) require(folders.findById(ownerId, folderId) != null, FOLDER_NOT_FOUND);
        if (sourceAssetId != null) require(assets.findById(ownerId, sourceAssetId) != null, SOURCE_NOT_FOUND);
        String codesJson = toJson(normalizeCategories(categoryCodes));
        List<GalleryAssetRow> created = new ArrayList<>();
        List<String> writtenKeys = new ArrayList<>();
        try {
            for (int index = 0; index < files.size(); index++) {
                MultipartFile file = files.get(index);
                require(file != null && !file.isEmpty(), INVALID_UPLOAD);
                require(file.getSize() <= MAX_FILE_BYTES, FILE_TOO_LARGE);
                byte[] content = file.getBytes();
                require(content.length > 0 && content.length <= MAX_FILE_BYTES, FILE_TOO_LARGE);
                DetectedImage image = inspector.inspect(content);
                String originalFileName = sanitizeFileName(file.getOriginalFilename(), image.extension());
                String name = deriveName(originalFileName);
                String storageKey = storage.store(ownerId, content, image.extension());
                writtenKeys.add(storageKey);
                String thumbnailKey = storageKey;
                MultipartFile thumbnail = thumbnails != null && index < thumbnails.size() ? thumbnails.get(index) : null;
                if (thumbnail != null && !thumbnail.isEmpty()) {
                    require(thumbnail.getSize() <= MAX_THUMBNAIL_BYTES, THUMBNAIL_TOO_LARGE);
                    byte[] thumbnailBytes = thumbnail.getBytes();
                    require(thumbnailBytes.length > 0 && thumbnailBytes.length <= MAX_THUMBNAIL_BYTES,
                            THUMBNAIL_TOO_LARGE);
                    DetectedImage thumbImage = inspector.inspect(thumbnailBytes);
                    // 缩略图只接受位图，避免在列表网格中嵌入可缩放矢量内容。
                    require(!"SVG".equals(thumbImage.fileType()), INVALID_UPLOAD);
                    thumbnailKey = storage.store(ownerId, thumbnailBytes, thumbImage.extension());
                    writtenKeys.add(thumbnailKey);
                }
                created.add(assets.create(ownerId, name, originalFileName, image.fileType(), image.mimeType(),
                        content.length, image.width(), image.height(), codesJson, folderId, storageKey,
                        thumbnailKey, sourceAssetId));
            }
        } catch (IOException ex) {
            cleanup(writtenKeys);
            throw exception(HTTP_500);
        } catch (RuntimeException ex) {
            cleanup(writtenKeys);
            throw ex;
        }
        return created.stream().map(this::toResp).toList();
    }

    @Override
    @Transactional
    public GalleryAssetRespVO update(GalleryAssetUpdateReqVO request) {
        long ownerId = owner.requireOwnerId();
        require(assets.findById(ownerId, request.id()) != null, HTTP_404);
        String name = normalizeName(request.name());
        String codesJson = toJson(normalizeCategories(request.categoryCodes()));
        if (request.folderId() != null) require(folders.findById(ownerId, request.folderId()) != null, FOLDER_NOT_FOUND);
        require(assets.update(ownerId, request.id(), name, codesJson, request.folderId()) > 0, HTTP_404);
        GalleryAssetRow updated = assets.findById(ownerId, request.id());
        require(updated != null, HTTP_404);
        return toResp(updated);
    }

    @Override
    @Transactional
    public void delete(List<Long> ids) {
        long ownerId = owner.requireOwnerId();
        List<Long> distinctIds = ids == null ? List.of() : ids.stream()
                .filter(Objects::nonNull).distinct().toList();
        require(!distinctIds.isEmpty(), HTTP_404);
        List<GalleryAssetRow> rows = assets.listByIds(ownerId, distinctIds);
        // 任一素材不存在或不属于当前账号时整批拒绝，避免部分删除。
        require(rows.size() == distinctIds.size(), HTTP_404);
        List<GalleryReferenceRespVO> used = references.listByAssets(ownerId, distinctIds);
        if (!used.isEmpty()) {
            Map<Long, String> assetNames = rows.stream().collect(Collectors.toMap(
                    GalleryAssetRow::id, GalleryAssetRow::name, (first, second) -> first));
            List<String> positions = used.stream()
                    .map(ref -> describeReference(assetNames.get(ref.assetId()), ref))
                    .distinct().limit(5).toList();
            String suffix = used.size() > 5 ? " 等 " + used.size() + " 处引用" : "";
            throw exception(new ErrorCode(409,
                    "素材正在被使用，请先解除引用或替换引用后再删除：" + String.join("、", positions) + suffix));
        }
        require(assets.markDeleted(ownerId, distinctIds, ownerId) == distinctIds.size(), HTTP_404);
        List<String> keys = rows.stream()
                .flatMap(row -> java.util.stream.Stream.of(row.storageKey(), row.thumbnailKey()))
                .filter(Objects::nonNull).distinct().toList();
        deleteFilesAfterCommit(keys);
    }

    @Override
    public GalleryFile loadFile(long id, boolean thumbnail) {
        long ownerId = owner.requireOwnerId();
        GalleryAssetRow row = assets.findById(ownerId, id);
        require(row != null, HTTP_404);
        boolean useThumbnail = thumbnail && row.thumbnailKey() != null && !row.thumbnailKey().isBlank();
        String key = useThumbnail ? row.thumbnailKey() : row.storageKey();
        byte[] content = storage.read(key);
        String mimeType = useThumbnail ? mimeForKey(key, row.mimeType()) : row.mimeType();
        return new GalleryFile(content, mimeType, row.originalFileName());
    }

    /** 删除记录提交后再清理磁盘文件，避免事务回滚造成素材无法读取。 */
    private void deleteFilesAfterCommit(List<String> keys) {
        if (keys.isEmpty()) return;
        Runnable cleanup = () -> keys.forEach(storage::delete);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    cleanup.run();
                }
            });
        } else {
            cleanup.run();
        }
    }

    private void cleanup(List<String> keys) {
        keys.forEach(storage::delete);
    }

    private String describeReference(String assetName, GalleryReferenceRespVO reference) {
        String position = reference.usageNote() != null && !reference.usageNote().isBlank()
                ? reference.usageNote()
                : reference.businessType() + "·" + reference.businessId() + "·" + reference.businessObjectId();
        return (assetName == null ? "" : "《" + assetName + "》") + position;
    }

    private GalleryAssetRespVO toResp(GalleryAssetRow row) {
        return new GalleryAssetRespVO(row.id(), row.name(), row.originalFileName(), row.fileType(),
                row.mimeType(), row.fileSize(), row.width(), row.height(), parseCategories(row.categoryCodesJson()),
                row.folderId(), row.sourceAssetId(), row.status(),
                row.referenceCount() == null ? 0 : row.referenceCount(), row.createTime(), row.updateTime());
    }

    private String normalizeName(String raw) {
        String name = raw == null ? "" : raw.strip();
        require(!name.isEmpty() && name.length() <= MAX_NAME_LENGTH && !INVALID_NAME_CHARS.matcher(name).find(),
                INVALID_NAME);
        return name;
    }

    private String normalizeKeyword(String raw) {
        if (raw == null) return null;
        String keyword = raw.strip();
        if (keyword.isEmpty()) return null;
        if (keyword.length() > 100) keyword = keyword.substring(0, 100);
        return keyword;
    }

    private String normalizeFileType(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String fileType = raw.strip().toUpperCase(Locale.ROOT);
        if ("JPG".equals(fileType)) fileType = "JPEG";
        require(FILE_TYPES.contains(fileType), INVALID_FILE_TYPE);
        return fileType;
    }

    private String normalizeSort(String raw) {
        if (raw == null || raw.isBlank()) return "newest";
        String sort = raw.strip().toLowerCase(Locale.ROOT);
        return SORTS.contains(sort) ? sort : "newest";
    }

    /** 分类编码去重并过滤保留值（all、uncategorized 仅用于筛选），同时最多 8 个。 */
    private List<String> normalizeCategories(List<String> raw) {
        if (raw == null) return List.of();
        LinkedHashMap<String, Boolean> codes = new LinkedHashMap<>();
        for (String item : raw) {
            if (item == null) continue;
            for (String part : item.split(",")) {
                String code = part.strip().toLowerCase(Locale.ROOT);
                if (code.isEmpty()) continue;
                if (!CATEGORY_CODE.matcher(code).matches() || RESERVED_CATEGORIES.contains(code)) {
                    throw exception(INVALID_CATEGORY);
                }
                codes.putIfAbsent(code, Boolean.TRUE);
            }
        }
        require(codes.size() <= 8, INVALID_CATEGORY);
        return List.copyOf(codes.keySet());
    }

    private String toJson(List<String> codes) {
        return codes.stream().map(code -> "\"" + code + "\"").collect(Collectors.joining(",", "[", "]"));
    }

    private List<String> parseCategories(String json) {
        if (json == null) return List.of();
        String body = json.strip();
        if (body.startsWith("[")) body = body.substring(1);
        if (body.endsWith("]")) body = body.substring(0, Math.max(0, body.length() - 1));
        if (body.isBlank()) return List.of();
        List<String> codes = new ArrayList<>();
        for (String part : body.split(",")) {
            String code = part.strip();
            if (code.length() >= 2 && code.startsWith("\"") && code.endsWith("\"")) {
                code = code.substring(1, code.length() - 1);
            }
            if (!code.isEmpty()) codes.add(code);
        }
        return List.copyOf(codes);
    }

    private String sanitizeFileName(String raw, String extension) {
        String name = raw == null ? "" : raw;
        int slash = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
        if (slash >= 0) name = name.substring(slash + 1);
        name = INVALID_NAME_CHARS.matcher(name).replaceAll("").replaceAll("[\\\\/:*?\"|]", "").strip();
        if (name.isEmpty()) name = "image." + extension;
        if (name.length() > 255) {
            int dot = name.lastIndexOf('.');
            String suffix = dot > 0 && name.length() - dot <= 12 ? name.substring(dot) : "." + extension;
            name = name.substring(0, Math.min(200, 255 - suffix.length())) + suffix;
        }
        return name;
    }

    private String deriveName(String fileName) {
        int dot = fileName.lastIndexOf('.');
        String base = (dot > 0 ? fileName.substring(0, dot) : fileName).strip();
        if (base.isEmpty()) base = "未命名图片";
        if (base.length() > 120) base = base.substring(0, 120).strip();
        return base;
    }

    private String mimeForKey(String key, String fallback) {
        String lower = key.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".png")) return "image/png";
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return "image/jpeg";
        if (lower.endsWith(".webp")) return "image/webp";
        if (lower.endsWith(".gif")) return "image/gif";
        if (lower.endsWith(".svg")) return "image/svg+xml";
        return fallback;
    }
}
