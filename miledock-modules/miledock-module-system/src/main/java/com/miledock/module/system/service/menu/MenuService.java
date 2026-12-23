package com.miledock.module.system.service.menu;

import com.miledock.module.system.api.permission.dto.MenuNodeDTO;
import com.miledock.module.system.controller.admin.menu.vo.MenuRespVO;
import com.miledock.module.system.controller.admin.menu.vo.MenuSaveReqVO;
import com.miledock.module.system.controller.admin.menu.vo.MenuStatusReqVO;

import java.util.List;

/** 菜单管理。 */
public interface MenuService {
    Long create(MenuSaveReqVO req);

    void update(MenuSaveReqVO req);

    void delete(long id);

    void status(MenuStatusReqVO req);

    MenuRespVO get(long id);

    List<MenuNodeDTO> tree();

    List<MenuNodeDTO> forUser(long uid);
}
