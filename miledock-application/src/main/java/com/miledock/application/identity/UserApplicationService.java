package com.miledock.application.identity;

import com.miledock.domain.identity.model.User;
import com.miledock.domain.identity.repository.UserRepository;
import com.miledock.types.exception.BusinessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.UUID;

/** 在事务内编排业务用户的创建、查询和禁用，由领域对象决定是否发生状态变化。 */
@Service
public class UserApplicationService {
    private final UserRepository repository;
    /**
     * 通过领域仓储读写业务用户。
     * @param repository 用户仓储
     */
    public UserApplicationService(UserRepository repository) { this.repository = repository; }
    /**
     * 在同一事务内创建并保存启用状态的业务用户。
     * @param username 全局唯一的业务用户名
     * @param displayName 用于展示的非空白名称
     * @return 新建用户的资料快照
     * @throws BusinessException 用户名或显示名称不合法，或用户名已被占用
     */
    @Transactional
    public UserResult create(String username, String displayName) {
        User user = User.create(username, displayName);
        repository.add(user);
        return UserResult.from(user);
    }
    /**
     * 在只读事务中查询用户，供调用方展示其当前资料。
     * @param id 业务用户标识
     * @return 查询到的用户资料快照
     * @throws BusinessException 用户不存在
     */
    @Transactional(readOnly = true)
    public UserResult get(UUID id) { return UserResult.from(load(id)); }
    /**
     * 在事务内禁用用户，已禁用时跳过写入以保留数据库版本。
     * @param id 待禁用的业务用户标识
     * @return 禁用后的用户资料快照
     * @throws BusinessException 用户不存在，或保存时发生版本冲突
     */
    @Transactional
    public UserResult disable(UUID id) {
        User user = load(id);
        if (user.disable()) repository.save(user);
        return UserResult.from(user);
    }
    /**
     * 为查询和禁用用例加载用户，统一处理缺失记录。
     * @param id 业务用户标识
     * @return 从仓储读取的领域对象
     * @throws BusinessException 无对应用户时报告 USER_NOT_FOUND
     */
    private User load(UUID id) {
        return repository.findById(id).orElseThrow(() -> new BusinessException("USER_NOT_FOUND", "用户不存在"));
    }
}
