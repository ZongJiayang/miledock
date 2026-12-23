package com.miledock.module.system.convert.menu;

import com.miledock.module.system.api.permission.dto.MenuNodeDTO;
import com.miledock.module.system.controller.admin.menu.vo.MenuRespVO;
import com.miledock.module.system.controller.admin.menu.vo.MenuSaveReqVO;
import com.miledock.module.system.dal.dataobject.MenuDO;

import org.mapstruct.*;

import java.util.List;

/** 菜单对象转换。 */
@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface MenuConvert {
    MenuRespVO view(MenuDO obj);

    MenuDO entity(MenuSaveReqVO req);

    MenuNodeDTO node(MenuDO obj, List<MenuNodeDTO> children);
}
