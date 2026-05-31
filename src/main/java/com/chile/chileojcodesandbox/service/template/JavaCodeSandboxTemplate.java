package com.chile.chileojcodesandbox.service.template;

import cn.hutool.core.io.FileUtil;
import cn.hutool.dfa.FoundWord;
import cn.hutool.dfa.WordTree;
import com.chile.chileojcodesandbox.model.*;
import com.chile.chileojcodesandbox.service.CodeSandbox;
import com.chile.chileojcodesandbox.util.ProcessUtil;
import lombok.extern.slf4j.Slf4j;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

/**
 * Java代码沙箱模板类（模板方法模式）
 */
@Slf4j
public abstract class JavaCodeSandboxTemplate implements CodeSandbox {

    /**
     * 当前用户目录
     */
    public static final String USER_DIR = System.getProperty("user.dir");

    /**
     * 全局代码目录
     */
    public static final String GLOBAL_CODE_DIR_NAME = "tmpCode";

    /**
     * 全局java文件名
     */
    public static final String GLOBAL_JAVA_CLASS_NAME = "Main.java";

    /**
     * 词汇黑名单
     */
    public static final List<String> BLACK_LIST = Arrays.asList("File", "exec");

    /**
     * 字典树
     */
    public static final WordTree WORD_TREE;

    static {
        WORD_TREE = new WordTree();
        WORD_TREE.addWords(BLACK_LIST);
    }

    /**
     * 执行代码（模板方法，定义算法骨架）
     */
    @Override
    public ExecuteCodeResponse executeCode(ExecuteCodeRequest executeCodeRequest) {
        log.info("代码沙箱开始执行代码");

        List<String> inputList = executeCodeRequest.getInputList();
        String code = executeCodeRequest.getCode();

        // 用户代码文件
        File userCodeFile = null;
        // 容器ID（Docker实现会用到，原生实现不需要）
        String containerId = null;

        try {
            // 0. 前置校验（代码安全校验）
            ExecuteCodeResponse validateResponse = preValidate(code);
            if (validateResponse != null) {
                return validateResponse;
            }

            // 1. 将用户代码保存为文件
            userCodeFile = saveCodeToFile(code);

            // 2. 编译代码文件
            ExecuteMessage compileMessage = compileCode(userCodeFile);
            if (compileMessage.getExitValue() != 0) {
                return ExecuteCodeResponse.builder()
                        .message("编译错误：" + compileMessage.getErrorMessage())
                        .judgeInfo(JudgeInfo.builder()
                                .time(0L)
                                .memory(0L)
                                .message(compileMessage.getErrorMessage())
                                .build())
                        .outputList(new ArrayList<>())
                        .status(2)
                        .build();
            }

            // 3. 初始化执行环境（钩子方法，子类实现）
            containerId = initExecutionEnvironment(userCodeFile);

            // 4. 运行用户代码（钩子方法，子类实现）
            ExecuteCodeResponse executeCodeResponse = runUserCode(inputList, containerId, userCodeFile);

            return executeCodeResponse;

        } catch (IOException e) {
            return getErrorResponse(e);
        } catch (Exception e) {
            log.error("代码执行异常", e);
            return getErrorResponse(e);
        } finally {
            // 5. 清理资源（钩子方法，子类实现）
            cleanupResources(containerId, userCodeFile);
        }
    }

    /**
     * 0. 前置校验（包含代码安全校验）
     * @param code 用户代码
     * @return 如果校验失败返回错误响应，否则返回null
     */
    protected ExecuteCodeResponse preValidate(String code) {
        // 黑名单校验
        FoundWord foundWord = WORD_TREE.matchWord(code);
        if (foundWord != null) {
            log.info("包含敏感词：{}", foundWord.getWord());
            return ExecuteCodeResponse.builder()
                    .message("包含敏感词：" + foundWord.getWord())
                    .judgeInfo(null)
                    .outputList(new ArrayList<>())
                    .status(2)
                    .build();
        }
        return null;
    }

    /**
     * 1. 将用户代码保存为文件
     * @param code 用户代码
     * @return 代码文件对象
     */
    public File saveCodeToFile(String code) {
        // 为每次执行创建唯一的ID，作为代码文件所在的文件夹名
        String executionId = UUID.randomUUID().toString();

        // 用户代码路径
        String userCodeParentPath = USER_DIR + File.separator + GLOBAL_CODE_DIR_NAME + File.separator + executionId;
        String userCodePath = userCodeParentPath + File.separator + GLOBAL_JAVA_CLASS_NAME;

        // 将用户代码保存为文件
        File userCodeFile = FileUtil.writeString(code, userCodePath, StandardCharsets.UTF_8);
        log.info("代码文件已保存到：{}", userCodePath);

        return userCodeFile;
    }

    /**
     * 2. 编译代码
     * @param userCodeFile 代码文件
     * @return 编译信息
     * @throws IOException
     */
    public ExecuteMessage compileCode(File userCodeFile) throws IOException {
        String compileCommand = String.format("javac -encoding utf-8 %s", userCodeFile.getAbsolutePath());
        Process compileProcess = Runtime.getRuntime().exec(compileCommand);
        ExecuteMessage compileMessage = ProcessUtil.runProcessAndGetMessage(compileProcess, "编译");
        return compileMessage;
    }

    /**
     * 3. 初始化执行环境（抽象方法，由子类实现）
     * @param userCodeFile 代码文件
     * @return 容器ID（原生实现返回null）
     * @throws Exception
     */
    protected abstract String initExecutionEnvironment(File userCodeFile) throws Exception;

    /**
     * 4. 运行用户代码（抽象方法，由子类实现）
     * @param inputList 输入参数列表
     * @param containerId 容器ID（原生实现可能为null）
     * @param userCodeFile 代码文件
     * @return 执行响应
     * @throws Exception
     */
    protected abstract ExecuteCodeResponse runUserCode(
            List<String> inputList,
            String containerId,
            File userCodeFile) throws Exception;

    /**
     * 5. 清理资源（钩子方法，子类可重写）
     * @param containerId 容器ID
     * @param userCodeFile 代码文件
     */
    protected void cleanupResources(String containerId, File userCodeFile) {
        // 清理用户代码文件
        if (userCodeFile != null && userCodeFile.getParentFile().exists()) {
            try {
                boolean del = FileUtil.del(userCodeFile.getParent());
                if (!del) {
                    log.error("删除临时文件失败：{}", userCodeFile.getParent());
                } else {
                    log.debug("临时文件已清理：{}", userCodeFile.getParent());
                }
            } catch (Exception e) {
                log.error("清理临时文件失败：{}", e.getMessage());
            }
        }
    }

    /**
     * 获取错误响应
     */
    protected ExecuteCodeResponse getErrorResponse(Exception e) {
        log.error("代码执行异常", e);
        return ExecuteCodeResponse.builder()
                .outputList(new ArrayList<>())
                .status(0)
                .message("系统错误：" + e.getMessage())
                .judgeInfo(JudgeInfo.builder()
                        .message("System Error")
                        .time(0L)
                        .memory(0L)
                        .build())
                .build();
    }
}