package com.chile.chileojcodesandbox.controller;

import com.chile.chileojcodesandbox.service.CodeSandbox;
import com.chile.chileojcodesandbox.factory.CodeSandboxFactory;
import com.chile.chileojcodesandbox.model.ExecuteCodeRequest;
import com.chile.chileojcodesandbox.model.ExecuteCodeResponse;
import com.chile.chileojcodesandbox.model.SandboxType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

@RestController
@RequestMapping("/main")
public class MainController {

    /**
     * 日志
     */
    private static final Logger log = LoggerFactory.getLogger(MainController.class);

    /**
     * 鉴权请求头
     */
    public static final String AUTH_REQUEST_HEADER = "auth";

    /**
     * 鉴权密钥
     */
    public static final String AUTH_REQUEST_SECRET = "secret";

    @Autowired
    private CodeSandboxFactory sandboxFactory;

    @GetMapping("/health")
    public String healthCheck() {
        return "Health Check OK!";
    }

    @PostMapping("/executeCode")
    public ExecuteCodeResponse executeCode(@RequestBody ExecuteCodeRequest executeCodeRequest,
                                           HttpServletRequest request, HttpServletResponse response
    ) {
        log.info("收到代码执行请求，沙箱类型：{}", executeCodeRequest.getSandboxType());
        String header = request.getHeader(AUTH_REQUEST_HEADER);
        if (!AUTH_REQUEST_SECRET.equals(header)) {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN); // 403 Forbidden——禁止访问
            return ExecuteCodeResponse.builder()
                    .status(-1)
                    .message("鉴权失败")
                    .outputList(null)
                    .judgeInfo(null)
                    .build();
        }
        // 获取沙箱类型（默认为Docker）
        SandboxType sandboxType = SandboxType.fromType(executeCodeRequest.getSandboxType());

        // 获取对应的沙箱实例
        CodeSandbox sandbox = sandboxFactory.getSandbox(sandboxType);

        // 执行代码
        return sandbox.executeCode(executeCodeRequest);
    }
}
