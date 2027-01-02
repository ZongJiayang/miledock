package com.miledock.module.gallery.service.storage;

import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.HTTP_500;
import static com.miledock.framework.common.util.ServiceExceptionUtil.exception;

import com.miledock.framework.common.exception.ErrorCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.UUID;

/** 本地磁盘存储：<root>/<ownerId>/<yyyyMM>/<uuid>.<ext>，仅通过归属校验后的接口读取。 */
@Component
public class LocalGalleryStorage implements GalleryStorage {
    private static final ErrorCode FILE_NOT_FOUND = new ErrorCode(404, "图片文件不存在");
    private final Path root;

    public LocalGalleryStorage(@Value("${miledock.gallery.storage-dir:./data/gallery}") String directory) {
        this.root = Paths.get(directory).toAbsolutePath().normalize();
    }

    @Override
    public String store(long ownerId, byte[] content, String extension) {
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        String month = String.format("%04d%02d", today.getYear(), today.getMonthValue());
        String key = ownerId + "/" + month + "/" + UUID.randomUUID() + "." + extension;
        Path target = resolve(key);
        try {
            Files.createDirectories(target.getParent());
            Files.write(target, content, StandardOpenOption.CREATE_NEW);
            return key;
        } catch (IOException ex) {
            throw exception(HTTP_500);
        }
    }

    @Override
    public byte[] read(String key) {
        Path target = resolve(key);
        try {
            return Files.readAllBytes(target);
        } catch (NoSuchFileException ex) {
            throw exception(FILE_NOT_FOUND);
        } catch (IOException ex) {
            throw exception(HTTP_500);
        }
    }

    @Override
    public void delete(String key) {
        try {
            Files.deleteIfExists(resolve(key));
        } catch (IOException ex) {
            // 删除文件失败不影响记录已被删除的结果，残留文件按所有者目录隔离。
        }
    }

    private Path resolve(String key) {
        Path target = root.resolve(key).normalize();
        // 存储键只能位于图库根目录内，防止路径穿越读取其他文件。
        if (!target.startsWith(root)) throw exception(FILE_NOT_FOUND);
        return target;
    }
}
