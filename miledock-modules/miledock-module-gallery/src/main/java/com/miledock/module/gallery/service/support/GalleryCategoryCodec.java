package com.miledock.module.gallery.service.support;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/** 素材分类编码与 jsonb 文本之间的互转，供客户端与管理端共用。 */
public final class GalleryCategoryCodec {
    private GalleryCategoryCodec() {
    }

    /** 将分类编码列表编码为 JSON 数组文本。 */
    public static String toJson(List<String> codes) {
        return codes.stream().map(code -> "\"" + code + "\"").collect(Collectors.joining(",", "[", "]"));
    }

    /** 解析数据库返回的分类编码 JSON 数组文本，异常或空值返回空列表。 */
    public static List<String> parse(String json) {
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
}
