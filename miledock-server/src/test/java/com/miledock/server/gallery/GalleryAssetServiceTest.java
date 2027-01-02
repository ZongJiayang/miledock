package com.miledock.server.gallery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.miledock.framework.common.exception.ServiceException;
import com.miledock.module.gallery.controller.client.asset.vo.GalleryAssetRespVO;
import com.miledock.module.gallery.controller.client.asset.vo.GalleryAssetUpdateReqVO;
import com.miledock.module.gallery.controller.client.reference.vo.GalleryReferenceRespVO;
import com.miledock.module.gallery.dal.mapper.GalleryAssetMapper;
import com.miledock.module.gallery.dal.mapper.GalleryFolderMapper;
import com.miledock.module.gallery.dal.mapper.GalleryReferenceMapper;
import com.miledock.module.gallery.service.asset.GalleryAssetRow;
import com.miledock.module.gallery.service.asset.GalleryAssetService;
import com.miledock.module.gallery.service.asset.GalleryAssetServiceImpl;
import com.miledock.module.gallery.service.image.GalleryImageInspector;
import com.miledock.module.gallery.service.storage.GalleryStorage;
import com.miledock.module.gallery.service.support.GalleryOwner;
import com.miledock.module.system.api.permission.PermissionApi;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

/** 覆盖图库上传校验、分类归一化、删除引用保护与资源归属范围。 */
class GalleryAssetServiceTest {
    private final GalleryAssetMapper assets = mock(GalleryAssetMapper.class);
    private final GalleryFolderMapper folders = mock(GalleryFolderMapper.class);
    private final GalleryReferenceMapper references = mock(GalleryReferenceMapper.class);
    private final GalleryStorage storage = mock(GalleryStorage.class);
    private final GalleryAssetService service;

    GalleryAssetServiceTest() {
        PermissionApi permissions = mock(PermissionApi.class);
        when(permissions.isEnabledUser(12L)).thenReturn(true);
        GalleryOwner owner = new GalleryOwner(() -> 12L, permissions);
        service = new GalleryAssetServiceImpl(owner, assets, folders, references,
                new GalleryImageInspector(), storage);
    }

    @BeforeEach
    void defaultStorageKeys() {
        List<String> keys = new ArrayList<>(List.of("12/202701/1.png", "12/202701/1-thumb.png"));
        when(storage.store(eq(12L), any(byte[].class), anyString())).thenAnswer(invocation ->
                keys.removeFirst());
    }

    @Test
    void uploadsValidatedImagesWithCategoriesAndThumbnail() {
        byte[] png = pngBytes(320, 240);
        MultipartFile file = new MockMultipartFile("files", "../我的图片.PNG", "image/png", png);
        MultipartFile thumbnail = new MockMultipartFile("thumbnails", "thumb.png", "image/png", png);
        when(assets.create(eq(12L), eq("我的图片"), eq("我的图片.PNG"), eq("PNG"), eq("image/png"),
                eq((long) png.length), eq(320), eq(240), eq("[\"space\",\"app\"]"), eq(5L),
                eq("12/202701/1.png"), eq("12/202701/1-thumb.png"), eq(null)))
                .thenAnswer(invocation -> row(31L, "我的图片", "PNG", "[\"space\",\"app\"]", 5L, 0));
        when(folders.findById(12L, 5L)).thenReturn(mock(com.miledock.module.gallery.controller.client.folder.vo.GalleryFolderRespVO.class));

        List<GalleryAssetRespVO> result = service.upload(List.of(file), List.of(thumbnail),
                List.of("space,app"), 5L, null);

        assertEquals(1, result.size());
        assertEquals(31L, result.getFirst().id());
        assertEquals(List.of("space", "app"), result.getFirst().categoryCodes());
        assertEquals("PNG", result.getFirst().fileType());
        verify(storage, org.mockito.Mockito.times(2)).store(eq(12L), any(byte[].class), eq("png"));
    }

    @Test
    void rejectsNonImageUploadWithoutWritingRecords() {
        MultipartFile fake = new MockMultipartFile("files", "fake.png", "image/png",
                "not really an image".getBytes());
        ServiceException error = assertThrows(ServiceException.class,
                () -> service.upload(List.of(fake), null, null, null, null));
        assertEquals(400, error.error().code());
        verify(assets, never()).create(anyLong(), anyString(), anyString(), anyString(), anyString(), anyLong(),
                anyInt(), anyInt(), anyString(), any(), anyString(), anyString(), any());
    }

    @Test
    void refusesDeletingReferencedAssetAndListsUsagePositions() {
        GalleryAssetRow row = row(31L, "桌面壁纸", "PNG", "[]", null, 1);
        when(assets.listByIds(12L, List.of(31L))).thenReturn(List.of(row));
        when(references.listByAssets(12L, List.of(31L))).thenReturn(List.of(
                new GalleryReferenceRespVO(1L, 31L, "space", "wallpaper", "home", "我的空间：首页背景", OffsetDateTime.now())));

        ServiceException error = assertThrows(ServiceException.class, () -> service.delete(List.of(31L)));

        assertEquals(409, error.error().code());
        assertTrue(error.error().msg().contains("我的空间：首页背景"));
        verify(assets, never()).markDeleted(anyLong(), anyList(), anyLong());
    }

    @Test
    void deletesUnreferencedAssetAndItsFiles() {
        GalleryAssetRow row = row(31L, "待删除", "PNG", "[]", null, 0);
        when(assets.listByIds(12L, List.of(31L))).thenReturn(List.of(row));
        when(references.listByAssets(12L, List.of(31L))).thenReturn(List.of());
        when(assets.markDeleted(12L, List.of(31L), 12L)).thenReturn(1);

        service.delete(List.of(31L));

        verify(assets).markDeleted(12L, List.of(31L), 12L);
        verify(storage).delete("12/202701/origin.png");
        verify(storage).delete("12/202701/thumb.png");
    }

    @Test
    void rejectsDeletingAssetOwnedByAnotherAccount() {
        when(assets.listByIds(12L, List.of(99L))).thenReturn(List.of());
        ServiceException error = assertThrows(ServiceException.class, () -> service.delete(List.of(99L)));
        assertEquals(404, error.error().code());
    }

    @Test
    void renamesAndMovesAssetAfterValidatingFolderOwnership() {
        when(assets.findById(12L, 31L))
                .thenReturn(row(31L, "旧名称", "PNG", "[]", null, 0))
                .thenReturn(row(31L, "新名称", "PNG", "[\"icon\"]", 8L, 0));
        when(folders.findById(12L, 8L)).thenReturn(mock(com.miledock.module.gallery.controller.client.folder.vo.GalleryFolderRespVO.class));
        when(assets.update(12L, 31L, "新名称", "[\"icon\"]", 8L)).thenReturn(1);

        GalleryAssetRespVO updated = service.update(
                new GalleryAssetUpdateReqVO(31L, "  新名称  ", List.of("icon"), 8L));

        assertEquals("新名称", updated.name());
        assertEquals(List.of("icon"), updated.categoryCodes());
        assertEquals(8L, updated.folderId());

        ServiceException error = assertThrows(ServiceException.class,
                () -> service.update(new GalleryAssetUpdateReqVO(31L, "新名称", List.of(), 99L)));
        assertEquals(404, error.error().code());
    }

    private static GalleryAssetRow row(long id, String name, String fileType, String categoriesJson,
                                       Long folderId, long referenceCount) {
        return new GalleryAssetRow(id, 12L, name, name + ".png", fileType, "image/png", 1024L, 320, 240,
                categoriesJson, folderId, "12/202701/origin.png", "12/202701/thumb.png", "ACTIVE", null,
                referenceCount, OffsetDateTime.now(), OffsetDateTime.now());
    }

    private static byte[] pngBytes(int width, int height) {
        byte[] png = new byte[33];
        byte[] magic = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
        System.arraycopy(magic, 0, png, 0, magic.length);
        System.arraycopy("IHDR".getBytes(java.nio.charset.StandardCharsets.US_ASCII), 0, png, 12, 4);
        png[16] = (byte) (width >>> 24);
        png[17] = (byte) (width >>> 16);
        png[18] = (byte) (width >>> 8);
        png[19] = (byte) width;
        png[20] = (byte) (height >>> 24);
        png[21] = (byte) (height >>> 16);
        png[22] = (byte) (height >>> 8);
        png[23] = (byte) height;
        return png;
    }
}
