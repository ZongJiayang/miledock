package com.miledock.framework.log.annotation;

import java.lang.annotation.*;

/** 记录管理操作。 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface OperationLog {
    String module();

    String action();
}
