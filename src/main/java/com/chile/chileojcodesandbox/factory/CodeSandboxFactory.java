package com.chile.chileojcodesandbox.factory;

import com.chile.chileojcodesandbox.service.CodeSandbox;
import com.chile.chileojcodesandbox.service.impl.JavaDockerCodeSandboxImpl;
import com.chile.chileojcodesandbox.service.impl.JavaCodeSandboxImpl;
import com.chile.chileojcodesandbox.model.SandboxType;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 代码沙箱工厂
 */
@Component
@Slf4j
public class CodeSandboxFactory {

    private final Map<SandboxType, CodeSandbox> sandboxCache = new ConcurrentHashMap<>();

    /**
     * 获取沙箱实例（带缓存）
     */
    public CodeSandbox getSandbox(SandboxType type) {
        return sandboxCache.computeIfAbsent(type, this::createSandbox);
    }

    /**
     * 创建沙箱实例
     */
    private CodeSandbox createSandbox(SandboxType type) {
        log.info("创建沙箱实例，类型：{}", type);
        switch (type) {
            case NATIVE:
                return new JavaCodeSandboxImpl();
            case DOCKER:
                return new JavaDockerCodeSandboxImpl();
            default:
                throw new IllegalArgumentException("不支持的沙箱类型：" + type);
        }
    }
}