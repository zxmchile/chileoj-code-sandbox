package com.chile.chileojcodesandbox.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.security.Permission;

/**
 * 默认安全管理
 */
public class DefaultSecurity extends SecurityManager{

    private static final Logger log = LoggerFactory.getLogger(DefaultSecurity.class);

    /**
     * 检查所有权限
     * @param perm   the requested permission.
     */
    @Override
    public void checkPermission(Permission perm) {
        log.info("检查到权限：{}", perm);
        super.checkPermission(perm);
    }
}
