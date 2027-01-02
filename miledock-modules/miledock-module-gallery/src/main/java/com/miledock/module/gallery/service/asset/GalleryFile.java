package com.miledock.module.gallery.service.asset;

/** 鉴权后读取到的图片内容：原图或缩略图字节与响应所需的 MIME、文件名。 */
public record GalleryFile(byte[] content, String mimeType, String fileName) {}
