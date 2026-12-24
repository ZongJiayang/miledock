package com.miledock.module.auth.api.account.dto;

/** 业务系统、命名空间、身份类型及稳定业务主键构成的身份定位键。 */
public record SubjectKeyDTO(String source, String scope, String type, String subjectId) {
    public SubjectKeyDTO {
        source = requireValue(source, 64);
        scope = requireValue(scope, 64);
        type = requireValue(type, 32);
        subjectId = requireValue(subjectId, 128);
    }

    /** 校验业务身份定位字段，保留大小写及来源系统的主键语义。 */
    private static String requireValue(String value, int limit) {
        if (value == null || value.isBlank() || !value.equals(value.strip())
                || value.length() > limit || value.indexOf(0) >= 0) {
            throw new IllegalArgumentException("业务身份定位字段无效");
        }
        return value;
    }
}
