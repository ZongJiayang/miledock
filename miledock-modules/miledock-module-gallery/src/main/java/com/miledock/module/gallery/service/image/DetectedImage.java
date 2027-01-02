package com.miledock.module.gallery.service.image;

/** 由文件内容识别出的图片格式与原始宽高，不信任客户端声明的扩展名与 MIME。 */
public record DetectedImage(String fileType, String mimeType, String extension, int width, int height) {}
