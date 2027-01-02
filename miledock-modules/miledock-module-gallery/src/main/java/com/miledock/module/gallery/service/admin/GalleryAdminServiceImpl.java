package com.miledock.module.gallery.service.admin;

import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.HTTP_404;
import static com.miledock.framework.common.util.ServiceExceptionUtil.exception;
import static com.miledock.framework.common.util.ServiceExceptionUtil.require;

import com.miledock.framework.common.exception.ErrorCode;
import com.miledock.framework.common.page.PageResult;
import com.miledock.module.gallery.controller.admin.asset.vo.GalleryAdminAssetListReqVO;
import com.miledock.module.gallery.controller.admin.asset.vo.GalleryAdminAssetRespVO;
import com.miledock.module.gallery.controller.admin.asset.vo.GalleryAdminOwnerRespVO;
import com.miledock.module.gallery.controller.client.reference.vo.GalleryReferenceRespVO;
import com.miledock.module.gallery.dal.mapper.GalleryAssetMapper;
import com.miledock.module.gallery.dal.mapper.GalleryReferenceMapper;
import com.miledock.module.gallery.service.asset.GalleryAdminAssetRow;
import com.miledock.module.gallery.service.asset.GalleryAdminOwnerRow;
import com.miledock.module.gallery.service.asset.GalleryFile;
import com.miledock.module.gallery.service.storage.GalleryStorage;
import com.miledock.module.gallery.service.support.GalleryCategoryCodec;
import com.miledock.module.gallery.service.support.GalleryOwner;
import com.miledock.module.system.api.user.UserProfileApi;
import com.miledock.module.system.api.user.dto.UserBriefDTO;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** 系统管理素材管理：跨账号检索与删除，引用保护与客户端保持一致。 */
@Service
@RequiredArgsConstructor
public class GalleryAdminServiceImpl implements GalleryAdminService {
    private static final Pattern CATEGORY_CODE = Pattern.compile("[a-z0-9_-]{1,32}");
    private static final Set<String> RESERVED_CATEGORIES = Set.of("all", "uncategorized");
    private static final Set<String> FILE_TYPES = Set.of("PNG", "JPEG", "WEBP", "GIF", "SVG");
    private static final Set<String> SORTS = Set.of("newest", "oldest", "name");
    private static final ErrorCode INVALID_FILTER = new ErrorCode(400, "素材筛选条件不合法");

    private final GalleryOwner owner;
    private final GalleryAssetMapper assets;
    private final GalleryReferenceMapper references;
    private final GalleryStorage storage;
    private final UserProfileApi users;

    @Override
    public PageResult<GalleryAdminAssetRespVO> page(GalleryAdminAssetListReqVO request) {
        Long ownerId = request.getOwnerId() != null && request.getOwnerId() > 0 ? request.getOwnerId() : null;
        String keyword = normalizeKeyword(request.getKeyword());
        String fileType = normalizeFileType(request.getFileType());
        String sort = normalizeSort(request.getSort());
        String category = request.getCategory() == null ? "" : request.getCategory().strip();
        boolean uncategorized = "uncategorized".equals(category);
        String categoryJson = null;
        if (!uncategorized && !category.isEmpty() && !"all".equals(category)) {
            require(CATEGORY_CODE.matcher(category).matches() && !RESERVED_CATEGORIES.contains(category),
                    INVALID_FILTER);
            categoryJson = "[\"" + category + "\"]";
        }
        long pageNo = Math.max(1, request.getPageNo());
        long pageSize = Math.min(100, Math.max(1, request.getPageSize()));
        long total = assets.countForAdmin(ownerId, keyword, fileType, categoryJson, uncategorized);
        long offset = (pageNo - 1) * pageSize;
        if (total == 0) return new PageResult<>(List.of(), 0);
        List<GalleryAdminAssetRow> rows = assets.listForAdmin(ownerId, keyword, fileType, categoryJson,
                uncategorized, sort, offset, pageSize);
        Map<Long, UserBriefDTO> briefUsers = users.mapBriefUsers(
                rows.stream().map(GalleryAdminAssetRow::ownerId).distinct().toList());
        List<GalleryAdminAssetRespVO> list = rows.stream()
                .map(row -> toResp(row, briefUsers.get(row.ownerId()))).toList();
        return new PageResult<>(list, total);
    }

    @Override
    public List<GalleryAdminOwnerRespVO> listOwners() {
        List<GalleryAdminOwnerRow> rows = assets.listOwners();
        Map<Long, UserBriefDTO> briefUsers = users.mapBriefUsers(
                rows.stream().map(GalleryAdminOwnerRow::ownerId).toList());
        return rows.stream().map(row -> {
            UserBriefDTO user = briefUsers.get(row.ownerId());
            return new GalleryAdminOwnerRespVO(row.ownerId(), userName(user), user == null ? null : user.code(),
                    row.assetCount() == null ? 0 : row.assetCount());
        }).toList();
    }

    @Override
    public List<GalleryReferenceRespVO> listReferences(long assetId) {
        require(assets.findByIdForAdmin(assetId) != null, HTTP_404);
        return references.listByAssetsForAdmin(List.of(assetId));
    }

    @Override
    @Transactional
    public void delete(List<Long> ids) {
        long operator = owner.requireOwnerId();
        List<Long> distinctIds = ids == null ? List.of() : ids.stream()
                .filter(Objects::nonNull).distinct().toList();
        require(!distinctIds.isEmpty(), HTTP_404);
        List<GalleryAdminAssetRow> rows = assets.listByIdsForAdmin(distinctIds);
        // 任一素材不存在时整批拒绝，避免部分删除。
        require(rows.size() == distinctIds.size(), HTTP_404);
        List<GalleryReferenceRespVO> used = references.listByAssetsForAdmin(distinctIds);
        if (!used.isEmpty()) {
            Map<Long, String> names = new HashMap<>();
            for (GalleryAdminAssetRow row : rows) names.put(row.id(), row.name());
            List<String> positions = used.stream()
                    .map(ref -> describeReference(names.get(ref.assetId()), ref))
                    .distinct().limit(5).toList();
            String suffix = used.size() > 5 ? " 等 " + used.size() + " 处引用" : "";
            throw exception(new ErrorCode(409,
                    "素材正在被使用，请先解除引用或替换引用后再删除：" + String.join("、", positions) + suffix));
        }
        require(assets.markDeletedForAdmin(distinctIds, operator) == distinctIds.size(), HTTP_404);
        List<String> keys = rows.stream()
                .flatMap(row -> java.util.stream.Stream.of(row.storageKey(), row.thumbnailKey()))
                .filter(Objects::nonNull).distinct().toList();
        deleteFilesAfterCommit(keys);
    }

    @Override
    public GalleryFile loadFile(long id, boolean thumbnail) {
        GalleryAdminAssetRow row = assets.findByIdForAdmin(id);
        require(row != null, HTTP_404);
        boolean useThumbnail = thumbnail && row.thumbnailKey() != null && !row.thumbnailKey().isBlank();
        String key = useThumbnail ? row.thumbnailKey() : row.storageKey();
        byte[] content = storage.read(key);
        String mimeType = useThumbnail ? mimeForKey(key, row.mimeType()) : row.mimeType();
        return new GalleryFile(content, mimeType, row.originalFileName());
    }

    private GalleryAdminAssetRespVO toResp(GalleryAdminAssetRow row, UserBriefDTO user) {
        return new GalleryAdminAssetRespVO(row.id(), row.ownerId(), userName(user), user == null ? null : user.code(),
                row.name(), row.originalFileName(), row.fileType(), row.mimeType(), row.fileSize(),
                row.width(), row.height(), GalleryCategoryCodec.parse(row.categoryCodesJson()), row.folderId(),
                row.folderName(), row.sourceAssetId(), row.status(),
                row.referenceCount() == null ? 0 : row.referenceCount(), row.createTime(), row.updateTime());
    }

    private String userName(UserBriefDTO user) {
        return user == null ? null : user.name();
    }

    private String describeReference(String assetName, GalleryReferenceRespVO reference) {
        String position = reference.usageNote() != null && !reference.usageNote().isBlank()
                ? reference.usageNote()
                : reference.businessType() + "·" + reference.businessId() + "·" + reference.businessObjectId();
        return (assetName == null ? "" : "《" + assetName + "》") + position;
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
        require(FILE_TYPES.contains(fileType), INVALID_FILTER);
        return fileType;
    }

    private String normalizeSort(String raw) {
        if (raw == null || raw.isBlank()) return "newest";
        String sort = raw.strip().toLowerCase(Locale.ROOT);
        return SORTS.contains(sort) ? sort : "newest";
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
