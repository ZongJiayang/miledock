package com.miledock.module.gallery.service.storage;

/** 图库文件存储：按所有者隔离，仅保存相对存储键，不直接对外暴露静态地址。 */
public interface GalleryStorage {
    /** 写入一份图片并返回相对存储键。 */
    String store(long ownerId, byte[] content, String extension);

    /** 按存储键读取图片字节，文件不存在时抛出 404 业务异常。 */
    byte[] read(String key);

    /** 删除存储键对应的文件，忽略不存在与删除失败。 */
    void delete(String key);
}
