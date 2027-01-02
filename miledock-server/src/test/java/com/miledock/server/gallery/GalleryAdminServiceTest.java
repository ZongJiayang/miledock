package com.miledock.server.gallery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.miledock.framework.common.exception.ServiceException;
import com.miledock.framework.common.page.PageResult;
import com.miledock.module.gallery.controller.admin.asset.vo.GalleryAdminAssetListReqVO;
import com.miledock.module.gallery.controller.admin.asset.vo.GalleryAdminAssetRespVO;
import com.miledock.module.gallery.controller.admin.asset.vo.GalleryAdminOwnerRespVO;
import com.miledock.module.gallery.controller.client.reference.vo.GalleryReferenceRespVO;
import com.miledock.module.gallery.dal.mapper.GalleryAssetMapper;
import com.miledock.module.gallery.dal.mapper.GalleryReferenceMapper;
import com.miledock.module.gallery.service.admin.GalleryAdminServiceImpl;
import com.miledock.module.gallery.service.asset.GalleryAdminAssetRow;
import com.miledock.module.gallery.service.asset.GalleryAdminOwnerRow;
import com.miledock.module.gallery.service.asset.GalleryFile;
import com.miledock.module.gallery.service.storage.GalleryStorage;
import com.miledock.module.gallery.service.support.GalleryOwner;
import com.miledock.module.system.api.permission.PermissionApi;
import com.miledock.module.system.api.user.UserProfileApi;
import com.miledock.module.system.api.user.dto.UserBriefDTO;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

/** 覆盖系统管理素材管理的账号归属补全、跨账号读取与引用保护。 */
class GalleryAdminServiceTest {
    private final GalleryAssetMapper assets = mock(GalleryAssetMapper.class);
    private final GalleryReferenceMapper references = mock(GalleryReferenceMapper.class);
    private final GalleryStorage storage = mock(GalleryStorage.class);
    private final UserProfileApi users = mock(UserProfileApi.class);
    private final GalleryAdminServiceImpl service;

    GalleryAdminServiceTest() {
        PermissionApi permissions = mock(PermissionApi.class);
        when(permissions.isEnabledUser(1L)).thenReturn(true);
        GalleryOwner owner = new GalleryOwner(() -> 1L, permissions);
        service = new GalleryAdminServiceImpl(owner, assets, references, storage, users);
    }

    @Test
    void pagesAcrossOwnersWithAccountAndCategoryInfo() {
        GalleryAdminAssetListReqVO req = new GalleryAdminAssetListReqVO();
        req.setCategory("space");
        req.setKeyword("  山湖  ");
        req.setSort("newest");
        when(assets.countForAdmin(null, "山湖", null, "[\"space\"]", false)).thenReturn(1L);
        GalleryAdminAssetRow row = row(11L, 3L, "春日山湖", "[\"space\",\"app\"]", 2L, "壁纸");
        when(assets.listForAdmin(null, "山湖", null, "[\"space\"]", false, "newest", 0L, 20L))
                .thenReturn(List.of(row));
        when(users.mapBriefUsers(anyCollection())).thenReturn(Map.of(3L, new UserBriefDTO(3L, "md_3", "普通用户")));

        PageResult<GalleryAdminAssetRespVO> result = service.page(req);

        assertEquals(1, result.total());
        GalleryAdminAssetRespVO vo = result.list().getFirst();
        assertEquals(3L, vo.ownerId());
        assertEquals("普通用户", vo.ownerName());
        assertEquals("md_3", vo.ownerCode());
        assertEquals(List.of("space", "app"), vo.categoryCodes());
        assertEquals("壁纸", vo.folderName());
        assertEquals(2L, vo.referenceCount());
    }

    @Test
    void listsOwnersWithFallbackNameWhenAccountMissing() {
        when(assets.listOwners()).thenReturn(List.of(
                new GalleryAdminOwnerRow(3L, 5L), new GalleryAdminOwnerRow(9L, 1L)));
        when(users.mapBriefUsers(anyCollection())).thenReturn(Map.of(3L, new UserBriefDTO(3L, "md_3", "普通用户")));

        List<GalleryAdminOwnerRespVO> owners = service.listOwners();

        assertEquals(2, owners.size());
        assertEquals("普通用户", owners.getFirst().ownerName());
        assertEquals(5L, owners.getFirst().assetCount());
        assertNull(owners.get(1).ownerName());
    }

    @Test
    void rejectsDeletingReferencedAssetWithUsagePositions() {
        GalleryAdminAssetRow row = row(11L, 3L, "春日山湖", "[\"space\"]", 1L, null);
        when(assets.listByIdsForAdmin(List.of(11L))).thenReturn(List.of(row));
        when(references.listByAssetsForAdmin(List.of(11L))).thenReturn(List.of(new GalleryReferenceRespVO(
                21L, 11L, "space", "wallpaper", "home", "我的空间：首页背景", OffsetDateTime.now())));

        ServiceException ex = assertThrows(ServiceException.class, () -> service.delete(List.of(11L)));

        assertEquals(409, ex.error().code());
        assertTrue(ex.getMessage().contains("《春日山湖》我的空间：首页背景"));
        verify(assets, never()).markDeletedForAdmin(anyList(), anyLong());
    }

    @Test
    void deletesUnreferencedAssetAcrossOwnersAndRemovesFiles() {
        GalleryAdminAssetRow row = row(12L, 3L, "未引用素材", "[]", 0L, null);
        when(assets.listByIdsForAdmin(List.of(12L))).thenReturn(List.of(row));
        when(references.listByAssetsForAdmin(List.of(12L))).thenReturn(List.of());
        when(assets.markDeletedForAdmin(List.of(12L), 1L)).thenReturn(1);

        service.delete(List.of(12L));

        verify(assets).markDeletedForAdmin(List.of(12L), 1L);
        verify(storage).delete("3/202701/12.png");
        verify(storage).delete("3/202701/12-thumb.png");
    }

    @Test
    void readsThumbnailFallingBackToOriginalWhenThumbnailMissing() {
        GalleryAdminAssetRow row = new GalleryAdminAssetRow(13L, 3L, "矢量图", "logo.svg", "SVG", "image/svg+xml",
                512L, 0, 0, "[]", null, "3/202701/13.svg", null, "ACTIVE", null, 0L,
                OffsetDateTime.now(), OffsetDateTime.now(), null);
        when(assets.findByIdForAdmin(13L)).thenReturn(row);
        when(storage.read("3/202701/13.svg")).thenReturn(new byte[]{1, 2});

        GalleryFile file = service.loadFile(13L, true);

        assertEquals("logo.svg", file.fileName());
        assertEquals("image/svg+xml", file.mimeType());
        assertEquals(2, file.content().length);
    }

    @Test
    void missingAssetReferenceLookupReturns404() {
        when(assets.findByIdForAdmin(99L)).thenReturn(null);

        ServiceException ex = assertThrows(ServiceException.class, () -> service.listReferences(99L));

        assertEquals(404, ex.error().code());
    }

    private GalleryAdminAssetRow row(long id, long ownerId, String name, String categoriesJson,
                                     long referenceCount, String folderName) {
        return new GalleryAdminAssetRow(id, ownerId, name, name + ".png", "PNG", "image/png", 2048L,
                1344, 756, categoriesJson, null, ownerId + "/202701/" + id + ".png",
                ownerId + "/202701/" + id + "-thumb.png", "ACTIVE", null, referenceCount,
                OffsetDateTime.now(), OffsetDateTime.now(), folderName);
    }
}
