package com.miledock.module.app.service.html;

import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.HTTP_413;
import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.HTTP_500;
import static com.miledock.framework.common.util.ServiceExceptionUtil.exception;
import static com.miledock.framework.common.util.ServiceExceptionUtil.require;

import com.miledock.framework.common.exception.ErrorCode;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;

/** 读取站点资源，校验相对路径和解压后的大小。资源仅存入数据库。 */
final class HtmlSitePackage {
    static final int MAX_BYTES = 1024 * 1024;
    private static final int MAX_FILES = 40;
    private static final String ENTRY = "index.html";
    private static final ErrorCode INVALID_PACKAGE = new ErrorCode(400, "ZIP 或文件夹中有无效或重复的文件路径");
    private static final ErrorCode INVALID_ZIP = new ErrorCode(400, "请选择有效的 ZIP 文件");
    private static final ErrorCode NO_ENTRY = new ErrorCode(400, "请在应用根目录放置 index.html");
    private static final ErrorCode TOO_MANY = new ErrorCode(400, "应用包最多包含 40 个文件");
    private static final Pattern UNSAFE_PATH = Pattern.compile("[\\\\:%?#\\p{Cc}\\p{Cf}]");

    private final Map<String, byte[]> files = new LinkedHashMap<>();
    private int size;

    static HtmlSitePackage read(List<MultipartFile> uploads, boolean zip) {
        HtmlSitePackage site = new HtmlSitePackage();
        try {
            if (zip) site.readZip(uploads.getFirst());
            else {
                for (MultipartFile upload : uploads) {
                    try (InputStream input = upload.getInputStream()) {
                        site.add(upload.getOriginalFilename(), input);
                    }
                }
            }
        } catch (ZipException | IllegalArgumentException ex) {
            throw exception(INVALID_ZIP);
        } catch (IOException ex) {
            throw exception(HTTP_500);
        }
        site.removeWrapperDirectory();
        require(site.files.containsKey(ENTRY), NO_ENTRY);
        return site;
    }

    private void readZip(MultipartFile upload) throws IOException {
        require(upload.getSize() <= MAX_BYTES, HTTP_413);
        // 通过 ZIP 中央目录校验文件，并限制读取量。始终只写临时压缩文件，不解压到磁盘。
        Path temporary = Files.createTempFile("miledock-site-", ".zip");
        try {
            upload.transferTo(temporary);
            try (ZipFile zip = new ZipFile(temporary.toFile())) {
                Enumeration<? extends ZipEntry> entries = zip.entries();
                while (entries.hasMoreElements()) {
                    ZipEntry entry = entries.nextElement();
                    if (entry.isDirectory()) continue;
                    try (InputStream input = zip.getInputStream(entry)) {
                        add(entry.getName(), input);
                    }
                    byte[] content = files.get(entry.getName());
                    CRC32 crc = new CRC32();
                    crc.update(content);
                    require(content.length == entry.getSize() && crc.getValue() == entry.getCrc(), INVALID_ZIP);
                }
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private void add(String path, InputStream input) throws IOException {
        require(files.size() < MAX_FILES, TOO_MANY);
        require(path != null && path.length() <= 512 && !UNSAFE_PATH.matcher(path).find(), INVALID_PACKAGE);
        for (String segment : path.split("/", -1)) {
            require(!segment.isBlank() && !segment.equals(".") && !segment.equals(".."), INVALID_PACKAGE);
        }
        require(!files.containsKey(path), INVALID_PACKAGE);
        byte[] bytes = input.readNBytes(MAX_BYTES - size + 1);
        require(bytes.length <= MAX_BYTES - size, HTTP_413);
        files.put(path, bytes);
        size += bytes.length;
    }

    private void removeWrapperDirectory() {
        if (files.containsKey(ENTRY) || files.isEmpty()) return;
        String first = files.keySet().iterator().next();
        int slash = first.indexOf('/');
        if (slash < 0) return;
        String prefix = first.substring(0, slash + 1);
        // 浏览器目录上传和常见 ZIP 会附带一层统一的外部目录。
        if (!files.containsKey(prefix + ENTRY) || !files.keySet().stream().allMatch(path -> path.startsWith(prefix))) {
            return;
        }
        Map<String, byte[]> relativeFiles = new LinkedHashMap<>();
        files.forEach((path, bytes) -> relativeFiles.put(path.substring(prefix.length()), bytes));
        files.clear();
        files.putAll(relativeFiles);
    }

    byte[] entry() {
        return files.get(ENTRY);
    }

    int size() {
        return size;
    }

    Map<String, String> encodedAssets() {
        Map<String, String> assets = new LinkedHashMap<>();
        files.forEach((path, bytes) -> {
            if (!ENTRY.equals(path)) assets.put(path, Base64.getEncoder().encodeToString(bytes));
        });
        return assets;
    }
}
