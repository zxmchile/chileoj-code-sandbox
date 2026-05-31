package com.chile.chileojcodesandbox.service.impl;

import com.chile.chileojcodesandbox.model.ExecuteCodeRequest;
import com.chile.chileojcodesandbox.model.ExecuteCodeResponse;
import com.chile.chileojcodesandbox.model.ExecuteMessage;
import com.chile.chileojcodesandbox.model.JudgeInfo;
import com.chile.chileojcodesandbox.security.DefaultSecurity;
import com.chile.chileojcodesandbox.service.template.JavaCodeSandboxTemplate;
import com.chile.chileojcodesandbox.util.ProcessUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;


/**
 * java代码沙箱实现
 */
@Service
@Slf4j
public class JavaCodeSandboxImpl extends JavaCodeSandboxTemplate {

    /**
     * 安全管理类路径
     */
    private static final String SECURITY_MANAGER_PATH = "D:\\Workspace\\JavaProjects\\ChileOJ\\chileoj-code-sandbox\\src\\main\\resources\\security";

    /**
     * 执行代码
     * @param executeCodeRequest
     * @return
     */
    @Override
    public ExecuteCodeResponse executeCode(ExecuteCodeRequest executeCodeRequest) {
        return super.executeCode(executeCodeRequest);
    }

    /**
     * 0.预校验
     * @param code 用户代码
     * @return
     */
    @Override
    protected ExecuteCodeResponse preValidate(String code) {
        return super.preValidate(code);
    }

    /**
     * 1.保存代码到文件
     * @param code 用户代码
     * @return
     */
    @Override
    public File saveCodeToFile(String code) {
        return super.saveCodeToFile(code);
    }

    /**
     * 2.编译代码
     * @param userCodeFile 代码文件
     * @return
     * @throws IOException
     */
    @Override
    public ExecuteMessage compileCode(File userCodeFile) throws IOException {
        return super.compileCode(userCodeFile);
    }

    /**
     * 3.初始化执行环境（java原生，无容器）
     * @param userCodeFile 代码文件
     * @return
     * @throws Exception
     */
    @Override
    protected String initExecutionEnvironment(File userCodeFile) throws Exception {
        return null;
    }

    /**
     * 4.运行用户代码
     * @param inputList 输入参数列表
     * @param containerId 容器ID（原生实现可能为null）
     * @param userCodeFile 代码文件
     * @return
     * @throws Exception
     */
    @Override
    protected ExecuteCodeResponse runUserCode(List<String> inputList, String containerId, File userCodeFile) throws Exception {
        List<String> outputList = new ArrayList<>();
        long maxTime = 0L;
        long maxMemory = 0L;

        String userCodeParentPath = userCodeFile.getParent();

        for (String inputArgs : inputList) {
            String runCommand = String.format(
                    "java -Dfile.encoding=utf-8 -cp %s Main %s",
                    userCodeParentPath, inputArgs);

            try {
                Process process = Runtime.getRuntime().exec(runCommand);
                ExecuteMessage executeMessage = ProcessUtil.runInteractProcessAndGetMessage(process, "运行", inputArgs);

                log.info("运行结果：{}", executeMessage.getMessage());

                if (executeMessage.getExitValue() != 0) {
                    log.info("运行错误：{}", executeMessage.getErrorMessage());
                    return ExecuteCodeResponse.builder()
                            .outputList(new ArrayList<>())
                            .status(3)
                            .judgeInfo(JudgeInfo.builder()
                                    .time(executeMessage.getTime())
                                    .memory(maxMemory)
                                    .message(executeMessage.getErrorMessage())
                                    .build())
                            .message(executeMessage.getErrorMessage())
                            .build();
                }

                maxTime = Math.max(executeMessage.getTime(), maxTime);
                String output = executeMessage.getMessage().trim();
                outputList.add(output);

                log.info("输入参数：{}，输出结果：{}", inputArgs, output);

            } catch (IOException e) {
                return getErrorResponse(e);
            }
        }

        log.info("代码沙箱执行代码结束");
        return ExecuteCodeResponse.builder()
                .outputList(outputList)
                .status(1)
                .message("Accept")
                .judgeInfo(JudgeInfo.builder()
                        .time(maxTime)
                        .memory(maxMemory)
                        .message("Accept")
                        .build())
                .build();
    }

    /**
     * 5.清理环境
     * @param containerId 容器ID
     * @param userCodeFile 代码文件
     */
    @Override
    protected void cleanupResources(String containerId, File userCodeFile) {
        super.cleanupResources(containerId, userCodeFile);
    }

    /**
     * 6.获取错误响应
     * @param e
     * @return
     */
    @Override
    protected ExecuteCodeResponse getErrorResponse(Exception e) {
        return super.getErrorResponse(e);
    }
}
