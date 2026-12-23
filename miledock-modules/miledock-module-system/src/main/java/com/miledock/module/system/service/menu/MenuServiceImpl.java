package com.miledock.module.system.service.menu;

import static com.miledock.framework.common.constant.GlobalErrorCodeConstants.*;
import static com.miledock.framework.common.util.ServiceExceptionUtil.*;
import static com.miledock.module.system.enums.ErrorCodeConstants.*;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.miledock.module.system.api.permission.dto.MenuNodeDTO;
import com.miledock.module.system.controller.admin.menu.vo.MenuRespVO;
import com.miledock.module.system.controller.admin.menu.vo.MenuSaveReqVO;
import com.miledock.module.system.controller.admin.menu.vo.MenuStatusReqVO;
import com.miledock.module.system.convert.menu.MenuConvert;
import com.miledock.module.system.dal.dataobject.MenuDO;
import com.miledock.module.system.dal.dataobject.RoleMenuDO;
import com.miledock.module.system.dal.mapper.MenuMapper;
import com.miledock.module.system.dal.mapper.RoleMapper;
import com.miledock.module.system.dal.mapper.RoleMenuMapper;
import com.miledock.module.system.enums.MenuType;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 菜单管理实现。 */
@Service
@RequiredArgsConstructor
public class MenuServiceImpl implements MenuService {
    private final MenuMapper menus;
    private final RoleMapper roles;
    private final MenuConvert convert;
    private final RoleMenuMapper grants;

    private MenuDO existing(long id) {
        var obj = menus.selectById(id);
        require(obj != null, HTTP_404);
        return obj;
    }

    @Override
    public MenuRespVO get(long id) {
        return convert.view(existing(id));
    }

    @Transactional
    @Override
    public Long create(MenuSaveReqVO req) {
        require(req.id() == null, HTTP_400);
        return save(req);
    }

    @Transactional
    @Override
    public void update(MenuSaveReqVO req) {
        require(req.id() != null, HTTP_400);
        save(req);
    }

    @Override
    public List<MenuNodeDTO> tree() {
        return build(
                menus.selectList(
                        Wrappers.<MenuDO>lambdaQuery().orderByAsc(MenuDO::getSort, MenuDO::getId)),
                false);
    }

    @Override
    public List<MenuNodeDTO> forUser(long uid) {
        return build(menus.granted(uid), true);
    }

    /** 一次读取后按父节点分组，缺少父级授权的菜单提升到根。 */
    private List<MenuNodeDTO> build(List<MenuDO> rows, boolean client) {
        Map<Long, MenuNodeDTO> nodes = new LinkedHashMap<>();
        for (var row : rows)
            if (!client || (!MenuType.BUTTON.name().equals(row.getType()) && row.getVisible()))
                nodes.put(row.getId(), convert.node(row, new ArrayList<>()));
        List<MenuNodeDTO> roots = new ArrayList<>();
        for (var node : nodes.values()) {
            var parent = nodes.get(node.parentId());
            if (parent == null) roots.add(node);
            else parent.children().add(node);
        }
        return roots;
    }

    private boolean hasChild(long id) {
        return menus.exists(Wrappers.<MenuDO>lambdaQuery().eq(MenuDO::getParentId, id));
    }

    /** 用同一个数据库锁串行化树结构写入，防止并发互设父节点。 */
    private Long save(MenuSaveReqVO req) {
        roles.lock();
        if (req.id() != null) existing(req.id());
        if (req.type() == MenuType.BUTTON)
            require(
                    req.permission() != null
                            && req.parentId() > 0
                            && (req.id() == null || !hasChild(req.id())),
                    INVALID_TREE);
        if (req.parentId() != 0) {
            Map<Long, MenuDO> index = new HashMap<>();
            menus.selectList(null).forEach(m -> index.put(m.getId(), m));
            Long cursor = req.parentId();
            Set<Long> seen = new HashSet<>();
            while (cursor != 0) {
                var parent = index.get(cursor);
                require(
                        parent != null
                                && !cursor.equals(req.id())
                                && seen.add(cursor)
                                && !MenuType.BUTTON.name().equals(parent.getType()),
                        INVALID_TREE);
                cursor = parent.getParentId();
            }
        }
        var obj = convert.entity(req);
        if (req.id() == null) menus.insert(obj);
        else menus.updateById(obj);
        return obj.getId();
    }

    @Transactional
    @Override
    public void status(MenuStatusReqVO req) {
        roles.lock();
        var obj = existing(req.id());
        obj.setStatus(req.status());
        menus.updateById(obj);
    }

    @Transactional
    @Override
    public void delete(long id) {
        roles.lock();
        existing(id);
        require(!hasChild(id), INVALID_TREE);
        grants.delete(Wrappers.<RoleMenuDO>lambdaQuery().eq(RoleMenuDO::getMenuId, id));
        menus.deleteById(id);
    }
}
