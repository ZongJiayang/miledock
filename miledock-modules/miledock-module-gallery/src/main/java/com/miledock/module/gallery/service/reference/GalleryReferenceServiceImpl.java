package com.miledock.module.gallery.service.reference;

import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.HTTP_404;
import static com.miledock.framework.common.util.ServiceExceptionUtil.exception;
import static com.miledock.framework.common.util.ServiceExceptionUtil.require;

import com.miledock.framework.common.exception.ErrorCode;
import com.miledock.module.gallery.api.GalleryReferenceApi;
import com.miledock.module.gallery.controller.client.reference.vo.GalleryReferenceBindReqVO;
import com.miledock.module.gallery.controller.client.reference.vo.GalleryReferenceRespVO;
import com.miledock.module.gallery.controller.client.reference.vo.GalleryReferenceUnbindReqVO;
import com.miledock.module.gallery.dal.mapper.GalleryAssetMapper;
import com.miledock.module.gallery.dal.mapper.GalleryReferenceMapper;
import com.miledock.module.gallery.service.support.GalleryOwner;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;

/** 素材引用服务：按业务位置登记引用，同一位置重复绑定视为替换。 */
@Service
@RequiredArgsConstructor
public class GalleryReferenceServiceImpl implements GalleryReferenceApi {
    private static final Pattern BUSINESS_TYPE = Pattern.compile("[a-z][a-z0-9_-]{0,31}");
    private static final Pattern INVALID_TEXT = Pattern.compile("[<>\\p{Cc}\\p{Cf}]");
    private static final int MAX_ID_LENGTH = 128;
    private static final int MAX_NOTE_LENGTH = 200;
    private static final ErrorCode INVALID_BUSINESS = new ErrorCode(400, "业务类型或业务位置不合法");
    private static final ErrorCode INVALID_NOTE = new ErrorCode(400, "使用说明不能超过 200 个字符");
    private static final ErrorCode ASSET_NOT_FOUND = new ErrorCode(404, "素材不存在");

    private final GalleryOwner owner;
    private final GalleryAssetMapper assets;
    private final GalleryReferenceMapper references;

    @Override
    @Transactional
    public GalleryReferenceRespVO bind(GalleryReferenceBindReqVO request) {
        long ownerId = owner.requireOwnerId();
        String businessType = requireBusinessType(request.businessType());
        String businessId = requireIdentifier(request.businessId());
        String businessObjectId = requireIdentifier(request.businessObjectId());
        String usageNote = normalizeNote(request.usageNote());
        require(assets.findById(ownerId, request.assetId()) != null, ASSET_NOT_FOUND);
        GalleryReferenceRespVO existing = references.findAtPosition(ownerId, businessType, businessId,
                businessObjectId);
        if (existing != null) {
            if (existing.assetId().equals(request.assetId()) && Objects.equals(existing.usageNote(), usageNote)) {
                return existing;
            }
            require(references.updatePosition(ownerId, existing.id(), request.assetId(), usageNote, ownerId) > 0,
                    HTTP_404);
            return new GalleryReferenceRespVO(existing.id(), request.assetId(), businessType, businessId,
                    businessObjectId, usageNote, existing.createTime());
        }
        return references.create(ownerId, request.assetId(), businessType, businessId, businessObjectId, usageNote);
    }

    @Override
    @Transactional
    public void unbind(GalleryReferenceUnbindReqVO request) {
        long ownerId = owner.requireOwnerId();
        references.unbindPosition(ownerId,
                requireBusinessType(request.businessType()),
                requireIdentifier(request.businessId()),
                requireIdentifier(request.businessObjectId()), ownerId);
    }

    @Override
    @Transactional
    public void unbindByBusiness(String businessType, String businessId) {
        long ownerId = owner.requireOwnerId();
        references.unbindBusiness(ownerId, requireBusinessType(businessType),
                requireIdentifier(businessId), ownerId);
    }

    @Override
    public List<GalleryReferenceRespVO> listByAsset(long assetId) {
        long ownerId = owner.requireOwnerId();
        require(assets.findById(ownerId, assetId) != null, ASSET_NOT_FOUND);
        return references.listByAsset(ownerId, assetId);
    }

    private String requireBusinessType(String raw) {
        String value = raw == null ? "" : raw.strip();
        require(BUSINESS_TYPE.matcher(value).matches(), INVALID_BUSINESS);
        return value;
    }

    private String requireIdentifier(String raw) {
        String value = raw == null ? "" : raw.strip();
        require(!value.isEmpty() && value.length() <= MAX_ID_LENGTH
                && !INVALID_TEXT.matcher(value).find(), INVALID_BUSINESS);
        return value;
    }

    private String normalizeNote(String raw) {
        if (raw == null) return null;
        String note = raw.strip();
        if (note.isEmpty()) return null;
        require(note.length() <= MAX_NOTE_LENGTH && !INVALID_TEXT.matcher(note).find(), INVALID_NOTE);
        return note;
    }
}
