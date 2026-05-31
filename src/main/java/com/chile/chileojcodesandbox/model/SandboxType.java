package com.chile.chileojcodesandbox.model;

/**
 * 沙箱类型枚举
 */
public enum SandboxType {
    /**
     * 原生沙箱
     */
    NATIVE("native"),
    
    /**
     * Docker沙箱
     */
    DOCKER("docker");

    private final String type;

    SandboxType(String type) {
        this.type = type;
    }

    public String getType() {
        return type;
    }

    public static SandboxType fromType(String type) {
        for (SandboxType sandboxType : SandboxType.values()) {
            if (sandboxType.getType().equalsIgnoreCase(type)) {
                return sandboxType;
            }
        }
        return DOCKER; // 默认使用Docker
    }
}