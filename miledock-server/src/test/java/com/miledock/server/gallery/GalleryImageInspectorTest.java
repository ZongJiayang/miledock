package com.miledock.server.gallery;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.miledock.framework.common.exception.ServiceException;
import com.miledock.module.gallery.service.image.DetectedImage;
import com.miledock.module.gallery.service.image.GalleryImageInspector;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

/** 校验图片格式魔数识别、宽高解析与 SVG 安全限制。 */
class GalleryImageInspectorTest {
    private final GalleryImageInspector inspector = new GalleryImageInspector();

    @Test
    void detectsPngDimensionsFromIhdr() {
        byte[] png = new byte[33];
        byte[] magic = {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
        System.arraycopy(magic, 0, png, 0, magic.length);
        putAscii(png, 12, "IHDR");
        putInt32Be(png, 16, 640);
        putInt32Be(png, 20, 480);
        DetectedImage image = inspector.inspect(png);
        assertEquals("PNG", image.fileType());
        assertEquals("image/png", image.mimeType());
        assertEquals("png", image.extension());
        assertEquals(640, image.width());
        assertEquals(480, image.height());
    }

    @Test
    void detectsGifAndJpegDimensions() {
        byte[] gif = new byte[20];
        putAscii(gif, 0, "GIF89a");
        gif[6] = 0x40;
        gif[7] = 0x01;
        gif[8] = (byte) 0xF0;
        gif[9] = 0x00;
        DetectedImage gifImage = inspector.inspect(gif);
        assertEquals("GIF", gifImage.fileType());
        assertEquals(320, gifImage.width());
        assertEquals(240, gifImage.height());

        ByteArrayOutputStream jpeg = new ByteArrayOutputStream();
        jpeg.writeBytes(new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00, 0x04, 0x00, 0x00});
        jpeg.writeBytes(new byte[]{(byte) 0xFF, (byte) 0xC0, 0x00, 0x11, 0x08, 0x01, 0x2C, 0x02, 0x58,
                0x03, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00});
        DetectedImage jpegImage = inspector.inspect(jpeg.toByteArray());
        assertEquals("JPEG", jpegImage.fileType());
        assertEquals("jpg", jpegImage.extension());
        assertEquals(600, jpegImage.width());
        assertEquals(300, jpegImage.height());
    }

    @Test
    void detectsWebpVp8xDimensions() {
        byte[] webp = new byte[30];
        putAscii(webp, 0, "RIFF");
        putAscii(webp, 8, "WEBP");
        putAscii(webp, 12, "VP8X");
        // 宽度 1023（存储 1022），高度 767（存储 766）
        webp[24] = (byte) 0xFE;
        webp[25] = 0x03;
        webp[26] = 0x00;
        webp[27] = (byte) 0xFE;
        webp[28] = 0x02;
        webp[29] = 0x00;
        DetectedImage image = inspector.inspect(webp);
        assertEquals("WEBP", image.fileType());
        assertEquals(1023, image.width());
        assertEquals(767, image.height());
    }

    @Test
    void parsesSvgDimensionsFromAttributesOrViewBox() {
        DetectedImage sized = inspector.inspect("""
                <?xml version="1.0" encoding="UTF-8"?>
                <svg xmlns="http://www.w3.org/2000/svg" width="120px" height="80">
                  <rect width="120" height="80" fill="#e2e8ef"/>
                </svg>
                """.getBytes(StandardCharsets.UTF_8));
        assertEquals("SVG", sized.fileType());
        assertEquals("image/svg+xml", sized.mimeType());
        assertEquals(120, sized.width());
        assertEquals(80, sized.height());

        DetectedImage viewBox = inspector.inspect("""
                <svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 300 200"><circle cx="10" cy="10" r="5"/></svg>
                """.getBytes(StandardCharsets.UTF_8));
        assertEquals(300, viewBox.width());
        assertEquals(200, viewBox.height());
    }

    @Test
    void rejectsSvgWithScriptsOrExternalReferences() {
        assertThrows(ServiceException.class, () -> inspector.inspect("""
                <svg xmlns="http://www.w3.org/2000/svg" width="10" height="10"><script>alert(1)</script></svg>
                """.getBytes(StandardCharsets.UTF_8)));
        assertThrows(ServiceException.class, () -> inspector.inspect("""
                <svg xmlns="http://www.w3.org/2000/svg" width="10" height="10"><image href="https://evil.example/a.png"/></svg>
                """.getBytes(StandardCharsets.UTF_8)));
        assertThrows(ServiceException.class, () -> inspector.inspect("""
                <svg xmlns="http://www.w3.org/2000/svg" width="10" height="10"><rect onclick="alert(1)"/></svg>
                """.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void rejectsUnsupportedContentEvenWithImageFileName() {
        ServiceException error = assertThrows(ServiceException.class,
                () -> inspector.inspect("not an image".getBytes(StandardCharsets.UTF_8)));
        assertEquals(400, error.error().code());
        assertThrows(ServiceException.class, () -> inspector.inspect(new byte[]{1, 2, 3}));
    }

    private static void putAscii(byte[] target, int offset, String text) {
        byte[] bytes = text.getBytes(StandardCharsets.US_ASCII);
        System.arraycopy(bytes, 0, target, offset, bytes.length);
    }

    private static void putInt32Be(byte[] target, int offset, int value) {
        target[offset] = (byte) (value >>> 24);
        target[offset + 1] = (byte) (value >>> 16);
        target[offset + 2] = (byte) (value >>> 8);
        target[offset + 3] = (byte) value;
    }
}
