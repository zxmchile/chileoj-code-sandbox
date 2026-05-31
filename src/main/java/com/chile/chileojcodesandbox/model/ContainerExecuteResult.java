package com.chile.chileojcodesandbox.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class ContainerExecuteResult {
    /**
     * 标准输出
     */
    private String output;

    /**
     * 错误输出
     */
    private String errorOutput;

    /**
     * 执行时间（毫秒）
     */
    private Long time;

    /**
     * 内存使用（KB）
     */
    private Long memory;

    /**
     * 退出码
     */
    private Integer exitCode;
}
