package com.miledock.framework.log.annotation;

import java.lang.annotation.*;

/** 显式启用、停用或覆盖接口操作日志。 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface OperationLog {
    boolean enabled() default true;

    String module() default "";

    String action() default "";

    /** 是否记录安全的请求摘要。 */
    boolean recordRequest() default true;

    /** 是否附加业务码或 HTTP 状态。 */
    boolean recordResponse() default false;
}
