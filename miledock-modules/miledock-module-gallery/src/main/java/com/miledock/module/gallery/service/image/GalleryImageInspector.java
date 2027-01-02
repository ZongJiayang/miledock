package com.miledock.module.gallery.service.image;

import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.HTTP_400;
import static com.miledock.framework.common.util.ServiceExceptionUtil.exception;
import static com.miledock.framework.common.util.ServiceExceptionUtil.require;

import com.miledock.framework.common.exception.ErrorCode;
import org.springframework.stereotype.Component;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 通过文件魔数识别 PNG/JPG/WEBP/GIF/SVG 并解析宽高，同时拒绝带脚本或外部引用的 SVG。 */
@Component
public class GalleryImageInspector {
    private static final ErrorCode INVALID_IMAGE = new ErrorCode(400, "仅支持 PNG、JPG、JPEG、WEBP、GIF、SVG 图片");
    private static final ErrorCode UNSAFE_SVG = new ErrorCode(400, "SVG 包含脚本或外部引用，请移除后重新上传");
    private static final ErrorCode INVALID_DIMENSION = new ErrorCode(400, "图片尺寸超过支持范围");
    private static final int MAX_DIMENSION = 20000;
    private static final byte[] PNG_MAGIC = {
            (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
    };
    private static final Pattern SVG_TAG = Pattern.compile("(?is)<svg\\b([^>]*)>");
    private static final Pattern SVG_UNSAFE = Pattern.compile(
            "(?is)<\\s*(script|foreignobject|iframe|embed|object|applet|audio|video)\\b"
                    + "|<\\s*!entity\\b"
                    + "|\\son[a-z]{2,}\\s*="
                    + "|javascript\\s*:"
                    + "|(?:xlink:href|href)\\s*=\\s*[\"']\\s*(?:https?:|//|data:)");
    private static final Pattern SVG_WIDTH = Pattern.compile(
            "(?i)\\bwidth\\s*=\\s*[\"']\\s*([0-9]+(?:\\.[0-9]+)?)\\s*(?:px)?\\s*[\"']");
    private static final Pattern SVG_HEIGHT = Pattern.compile(
            "(?i)\\bheight\\s*=\\s*[\"']\\s*([0-9]+(?:\\.[0-9]+)?)\\s*(?:px)?\\s*[\"']");
    private static final Pattern SVG_VIEW_BOX = Pattern.compile(
            "(?i)\\bviewBox\\s*=\\s*[\"']\\s*[-0-9.]+[\\s,]+[-0-9.]+[\\s,]+([0-9.]+)[\\s,]+([0-9.]+)\\s*[\"']");

    /**
     * 解析图片真实格式与宽高；文件内容不合法时抛出业务异常。
     *
     * @param bytes 原始图片字节
     * @return 识别出的格式、MIME、扩展名与宽高
     */
    public DetectedImage inspect(byte[] bytes) {
        require(bytes != null && bytes.length >= 4, INVALID_IMAGE);
        if (startsWith(bytes, PNG_MAGIC)) return inspectPng(bytes);
        if (bytes.length >= 6 && startsWith(bytes, "GIF87a".getBytes(StandardCharsets.US_ASCII))
                || bytes.length >= 6 && startsWith(bytes, "GIF89a".getBytes(StandardCharsets.US_ASCII))) {
            return inspectGif(bytes);
        }
        if ((bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xD8) return inspectJpeg(bytes);
        if (bytes.length >= 12 && startsWith(bytes, "RIFF".getBytes(StandardCharsets.US_ASCII))
                && matchesAscii(bytes, 8, "WEBP")) {
            return inspectWebp(bytes);
        }
        if (looksLikeSvg(bytes)) return inspectSvg(bytes);
        throw exception(INVALID_IMAGE);
    }

    private DetectedImage inspectPng(byte[] bytes) {
        require(bytes.length >= 24 && matchesAscii(bytes, 12, "IHDR"), INVALID_IMAGE);
        int width = int32BE(bytes, 16);
        int height = int32BE(bytes, 20);
        return raster("PNG", "image/png", "png", width, height);
    }

    private DetectedImage inspectGif(byte[] bytes) {
        require(bytes.length >= 10, INVALID_IMAGE);
        int width = uint16LE(bytes, 6);
        int height = uint16LE(bytes, 8);
        return raster("GIF", "image/gif", "gif", width, height);
    }

    private DetectedImage inspectJpeg(byte[] bytes) {
        int index = 2;
        while (index + 9 < bytes.length) {
            if ((bytes[index] & 0xFF) != 0xFF) {
                index++;
                continue;
            }
            int marker = bytes[index + 1] & 0xFF;
            // 填充字节与无长度的标记直接跳过。
            if (marker == 0xFF) {
                index++;
                continue;
            }
            if (marker == 0xD8 || marker == 0x01 || (marker >= 0xD0 && marker <= 0xD7)) {
                index += 2;
                continue;
            }
            if (marker == 0xDA || marker == 0xD9) break;
            int length = uint16BE(bytes, index + 2);
            if (length < 2 || index + 2 + length > bytes.length) break;
            if (marker >= 0xC0 && marker <= 0xCF && marker != 0xC4 && marker != 0xC8 && marker != 0xCC) {
                int height = uint16BE(bytes, index + 5);
                int width = uint16BE(bytes, index + 7);
                return raster("JPEG", "image/jpeg", "jpg", width, height);
            }
            index += 2 + length;
        }
        throw exception(INVALID_IMAGE);
    }

    private DetectedImage inspectWebp(byte[] bytes) {
        require(bytes.length >= 30, INVALID_IMAGE);
        if (matchesAscii(bytes, 12, "VP8X")) {
            int width = 1 + uint24LE(bytes, 24);
            int height = 1 + uint24LE(bytes, 27);
            return raster("WEBP", "image/webp", "webp", width, height);
        }
        if (matchesAscii(bytes, 12, "VP8L")) {
            require((bytes[20] & 0xFF) == 0x2F, INVALID_IMAGE);
            int bits = int32LE(bytes, 21);
            int width = (bits & 0x3FFF) + 1;
            int height = ((bits >> 14) & 0x3FFF) + 1;
            return raster("WEBP", "image/webp", "webp", width, height);
        }
        if (matchesAscii(bytes, 12, "VP8 ")) {
            require((bytes[23] & 0xFF) == 0x9D && (bytes[24] & 0xFF) == 0x01 && (bytes[25] & 0xFF) == 0x2A,
                    INVALID_IMAGE);
            int width = uint16LE(bytes, 26) & 0x3FFF;
            int height = uint16LE(bytes, 28) & 0x3FFF;
            return raster("WEBP", "image/webp", "webp", width, height);
        }
        throw exception(INVALID_IMAGE);
    }

    private boolean looksLikeSvg(byte[] bytes) {
        int index = 0;
        // 跳过 UTF-8 BOM 与空白后用文本方式判断根元素。
        if (bytes.length >= 3 && (bytes[0] & 0xFF) == 0xEF && (bytes[1] & 0xFF) == 0xBB
                && (bytes[2] & 0xFF) == 0xBF) {
            index = 3;
        }
        while (index < bytes.length && (bytes[index] == ' ' || bytes[index] == '\n'
                || bytes[index] == '\r' || bytes[index] == '\t')) {
            index++;
        }
        if (index >= bytes.length || bytes[index] != '<') return false;
        String text = decodeUtf8(bytes);
        if (text == null) return false;
        String body = stripProlog(text);
        return body.regionMatches(true, 0, "<svg", 0, 4);
    }

    private DetectedImage inspectSvg(byte[] bytes) {
        String text = decodeUtf8(bytes);
        require(text != null && text.indexOf('\0') < 0, INVALID_IMAGE);
        String body = stripProlog(text);
        Matcher unsafe = SVG_UNSAFE.matcher(body);
        require(!unsafe.find(), UNSAFE_SVG);
        Matcher tag = SVG_TAG.matcher(body);
        require(tag.find(), INVALID_IMAGE);
        String attributes = tag.group(1);
        int width = roundPositive(attributeNumber(SVG_WIDTH, attributes));
        int height = roundPositive(attributeNumber(SVG_HEIGHT, attributes));
        if (width == 0 || height == 0) {
            Matcher viewBox = SVG_VIEW_BOX.matcher(attributes);
            if (viewBox.find()) {
                if (width == 0) width = roundPositive(Double.parseDouble(viewBox.group(1)));
                if (height == 0) height = roundPositive(Double.parseDouble(viewBox.group(2)));
            }
        }
        if (width > MAX_DIMENSION || height > MAX_DIMENSION) throw exception(INVALID_DIMENSION);
        return new DetectedImage("SVG", "image/svg+xml", "svg", width, height);
    }

    private static String stripProlog(String text) {
        String body = text.stripLeading();
        // 依次去掉 BOM、XML 声明、注释与 DOCTYPE，找到真正的根元素。
        boolean changed = true;
        while (changed) {
            changed = false;
            if (body.startsWith("\uFEFF")) {
                body = body.substring(1).stripLeading();
                changed = true;
            } else if (body.regionMatches(true, 0, "<?xml", 0, 5)) {
                int end = body.indexOf("?>");
                if (end < 0) return "";
                body = body.substring(end + 2).stripLeading();
                changed = true;
            } else if (body.startsWith("<!--")) {
                int end = body.indexOf("-->");
                if (end < 0) return "";
                body = body.substring(end + 3).stripLeading();
                changed = true;
            } else if (body.regionMatches(true, 0, "<!DOCTYPE", 0, 9)) {
                int end = body.indexOf('>');
                if (end < 0) return "";
                body = body.substring(end + 1).stripLeading();
                changed = true;
            }
        }
        return body;
    }

    private static String decodeUtf8(byte[] bytes) {
        try {
            return StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(bytes)).toString();
        } catch (CharacterCodingException ex) {
            return null;
        }
    }

    private static double attributeNumber(Pattern pattern, String attributes) {
        Matcher matcher = pattern.matcher(attributes);
        if (!matcher.find()) return 0;
        try {
            return Double.parseDouble(matcher.group(1));
        } catch (NumberFormatException ex) {
            return 0;
        }
    }

    private static int roundPositive(double value) {
        if (!(value > 0)) return 0;
        return (int) Math.round(value);
    }

    private DetectedImage raster(String fileType, String mimeType, String extension, int width, int height) {
        require(width > 0 && height > 0, INVALID_IMAGE);
        require(width <= MAX_DIMENSION && height <= MAX_DIMENSION, INVALID_DIMENSION);
        return new DetectedImage(fileType, mimeType, extension, width, height);
    }

    private static boolean startsWith(byte[] bytes, byte[] head) {
        if (bytes.length < head.length) return false;
        for (int i = 0; i < head.length; i++) {
            if (bytes[i] != head[i]) return false;
        }
        return true;
    }

    private static boolean matchesAscii(byte[] bytes, int offset, String value) {
        if (bytes.length < offset + value.length()) return false;
        for (int i = 0; i < value.length(); i++) {
            if (bytes[offset + i] != (byte) value.charAt(i)) return false;
        }
        return true;
    }

    private static int int32BE(byte[] bytes, int offset) {
        return ((bytes[offset] & 0xFF) << 24) | ((bytes[offset + 1] & 0xFF) << 16)
                | ((bytes[offset + 2] & 0xFF) << 8) | (bytes[offset + 3] & 0xFF);
    }

    private static int int32LE(byte[] bytes, int offset) {
        return (bytes[offset] & 0xFF) | ((bytes[offset + 1] & 0xFF) << 8)
                | ((bytes[offset + 2] & 0xFF) << 16) | ((bytes[offset + 3] & 0xFF) << 24);
    }

    private static int uint24LE(byte[] bytes, int offset) {
        return (bytes[offset] & 0xFF) | ((bytes[offset + 1] & 0xFF) << 8) | ((bytes[offset + 2] & 0xFF) << 16);
    }

    private static int uint16LE(byte[] bytes, int offset) {
        return (bytes[offset] & 0xFF) | ((bytes[offset + 1] & 0xFF) << 8);
    }

    private static int uint16BE(byte[] bytes, int offset) {
        return ((bytes[offset] & 0xFF) << 8) | (bytes[offset + 1] & 0xFF);
    }

    /** 供接口层使用的格式白名单描述，避免各处重复硬编码。 */
    public static boolean isSupportedExtension(String fileName) {
        String lower = fileName == null ? "" : fileName.toLowerCase(Locale.ROOT);
        return lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg")
                || lower.endsWith(".webp") || lower.endsWith(".gif") || lower.endsWith(".svg");
    }
}
