package com.miledock.module.app.dal.mapper;

import com.miledock.module.app.controller.client.html.vo.HtmlAppRespVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/** 保存单文件应用，按平台用户隔离作品和正文。 */
@Mapper
public interface HtmlAppMapper {
    HtmlAppRespVO save(@Param("ownerId") long ownerId, @Param("appCode") String appCode,
                       @Param("centerCode") String centerCode, @Param("name") String name,
                       @Param("fileName") String fileName, @Param("source") String source,
                       @Param("assets") String assets, @Param("packageSize") Integer packageSize);

    List<HtmlAppRespVO> listByOwner(@Param("ownerId") long ownerId);

    HtmlAppRespVO findByOwnerAndCode(@Param("ownerId") long ownerId, @Param("appCode") String appCode);
}
