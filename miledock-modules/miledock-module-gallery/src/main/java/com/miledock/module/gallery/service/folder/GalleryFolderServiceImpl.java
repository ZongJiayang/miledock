package com.miledock.module.gallery.service.folder;

import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.HTTP_404;
import static com.miledock.framework.common.util.ServiceExceptionUtil.exception;
import static com.miledock.framework.common.util.ServiceExceptionUtil.require;

import com.miledock.framework.common.exception.ErrorCode;
import com.miledock.module.gallery.controller.client.folder.vo.GalleryFolderCreateReqVO;
import com.miledock.module.gallery.controller.client.folder.vo.GalleryFolderRespVO;
import com.miledock.module.gallery.controller.client.folder.vo.GalleryFolderUpdateReqVO;
import com.miledock.module.gallery.dal.mapper.GalleryAssetMapper;
import com.miledock.module.gallery.dal.mapper.GalleryFolderMapper;
import com.miledock.module.gallery.service.support.GalleryOwner;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/** 图库文件夹服务：校验层级、重名与循环引用，删除时只解除归类。 */
@Service
@RequiredArgsConstructor
public class GalleryFolderServiceImpl implements GalleryFolderService {
    private static final int MAX_NAME_LENGTH = 32;
    private static final int MAX_SORT = 9999;
    private static final int MAX_DEPTH = 50;
    private static final Pattern INVALID_NAME_CHARS = Pattern.compile("[<>\\p{Cc}\\p{Cf}]");
    private static final Pattern CATEGORY_CODE = Pattern.compile("[a-z0-9_-]{1,32}");
    private static final Set<String> RESERVED_CATEGORIES = Set.of("all", "uncategorized");
    private static final ErrorCode INVALID_NAME = new ErrorCode(400, "文件夹名称需为 1 到 32 个字符");
    private static final ErrorCode INVALID_CATEGORY = new ErrorCode(400, "文件夹默认分类编码不合法");
    private static final ErrorCode INVALID_SORT = new ErrorCode(400, "排序值需为 0 到 9999 的整数");
    private static final ErrorCode DUPLICATE_NAME = new ErrorCode(409, "同目录下已存在同名文件夹");
    private static final ErrorCode FOLDER_NOT_FOUND = new ErrorCode(404, "文件夹不存在");
    private static final ErrorCode INVALID_PARENT = new ErrorCode(400, "父文件夹不能是自身或其子文件夹");

    private final GalleryOwner owner;
    private final GalleryFolderMapper folders;
    private final GalleryAssetMapper assets;

    @Override
    public List<GalleryFolderRespVO> list() {
        return folders.listByOwner(owner.requireOwnerId());
    }

    @Override
    @Transactional
    public GalleryFolderRespVO create(GalleryFolderCreateReqVO request) {
        long ownerId = owner.requireOwnerId();
        String name = normalizeName(request.name());
        long parentId = request.parentId() == null ? 0L : request.parentId();
        if (parentId > 0) require(folders.findById(ownerId, parentId) != null, FOLDER_NOT_FOUND);
        require(folders.countByName(ownerId, parentId, name, null) == 0, DUPLICATE_NAME);
        String categoryCode = normalizeCategory(request.categoryCode());
        int sort = normalizeSort(request.sort() == null ? 0 : request.sort());
        return folders.create(ownerId, name, parentId, categoryCode, sort);
    }

    @Override
    @Transactional
    public void update(GalleryFolderUpdateReqVO request) {
        long ownerId = owner.requireOwnerId();
        GalleryFolderRespVO existing = folders.findById(ownerId, request.id());
        require(existing != null, HTTP_404);
        String name = normalizeName(request.name());
        long parentId = request.parentId() == null ? existing.parentId() : request.parentId();
        long sort = request.sort() == null ? existing.sort() : request.sort();
        String categoryCode = request.categoryCode() == null
                ? existing.categoryCode() : normalizeCategory(request.categoryCode());
        require(sort >= 0 && sort <= MAX_SORT, INVALID_SORT);
        if (parentId > 0) {
            require(folders.findById(ownerId, parentId) != null, FOLDER_NOT_FOUND);
            ensureNotDescendant(ownerId, request.id(), parentId);
        }
        require(folders.countByName(ownerId, parentId, name, request.id()) == 0, DUPLICATE_NAME);
        require(folders.update(ownerId, request.id(), name, parentId, categoryCode, (int) sort) > 0, HTTP_404);
    }

    @Override
    @Transactional
    public void delete(long id) {
        long ownerId = owner.requireOwnerId();
        GalleryFolderRespVO existing = folders.findById(ownerId, id);
        require(existing != null, HTTP_404);
        // 素材仅移出文件夹，子文件夹上移到被删除文件夹的原父级。
        assets.clearFolder(ownerId, id, ownerId);
        folders.moveChildren(ownerId, id, existing.parentId(), ownerId);
        require(folders.delete(ownerId, id, ownerId) > 0, HTTP_404);
    }

    /** 沿父级向上查找，避免把文件夹移动到自身或其子文件夹下形成环。 */
    private void ensureNotDescendant(long ownerId, long folderId, long targetParentId) {
        long current = targetParentId;
        for (int depth = 0; depth < MAX_DEPTH && current > 0; depth++) {
            require(current != folderId, INVALID_PARENT);
            GalleryFolderRespVO parent = folders.findById(ownerId, current);
            if (parent == null) break;
            current = parent.parentId();
        }
        require(current != folderId, INVALID_PARENT);
    }

    private String normalizeName(String raw) {
        String name = raw == null ? "" : raw.strip();
        require(!name.isEmpty() && name.length() <= MAX_NAME_LENGTH
                && !INVALID_NAME_CHARS.matcher(name).find(), INVALID_NAME);
        return name;
    }

    private String normalizeCategory(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String code = raw.strip().toLowerCase(java.util.Locale.ROOT);
        require(CATEGORY_CODE.matcher(code).matches() && !RESERVED_CATEGORIES.contains(code), INVALID_CATEGORY);
        return code;
    }

    private int normalizeSort(int sort) {
        require(sort >= 0 && sort <= MAX_SORT, INVALID_SORT);
        return sort;
    }
}
