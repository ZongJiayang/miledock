package com.miledock.module.appbackend.framework;

import com.miledock.module.appbackend.enums.DataEnv;

/** 服务端构建的可信执行上下文，客户端不能构造或覆盖。 */
public record DataContext(long ownerId, long appId, DataEnv env) {
    /** 管理端固定使用 TEST 环境。 */
    public static DataContext test(long ownerId, long appId) {
        return new DataContext(ownerId, appId, DataEnv.TEST);
    }

    /** HTML 运行固定使用 PROD 环境。 */
    public static DataContext prod(long ownerId, long appId) {
        return new DataContext(ownerId, appId, DataEnv.PROD);
    }
}
