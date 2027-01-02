package com.miledock.module.gallery.constant.permission;

/** 系统管理「素材管理」权限，与 sql/gallery_admin_postgresql.sql 中的权限码保持一致。 */
public interface GalleryAdminPermissions {
    String QUERY = "gallery:asset:query";
    String DELETE = "gallery:asset:delete";
}
