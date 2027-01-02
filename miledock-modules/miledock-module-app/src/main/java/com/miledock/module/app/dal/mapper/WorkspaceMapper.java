package com.miledock.module.app.dal.mapper;

import com.miledock.module.app.controller.client.workspace.vo.WorkspaceRespVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/** 按当前账号读写工作区快照。 */
@Mapper
public interface WorkspaceMapper {

    /** 查询指定账号的快照，账号从未保存时返回 null。 */
    WorkspaceRespVO findByOwner(@Param("ownerId") long ownerId);

    /** 按账号原子替换快照，返回保存后的载荷与版本。 */
    WorkspaceRespVO save(@Param("ownerId") long ownerId, @Param("payload") String payload);
}
