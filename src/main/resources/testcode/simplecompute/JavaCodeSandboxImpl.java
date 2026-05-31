package com.chile.chileojcodesandbox;

import cn.hutool.core.io.FileUtil;
import cn.hutool.core.io.resource.ResourceUtil;
import cn.hutool.dfa.FoundWord;
import cn.hutool.dfa.WordTree;
import com.chile.chileojcodesandbox.model.ExecuteCodeRequest;
import com.chile.chileojcodesandbox.model.ExecuteCodeResponse;
import com.chile.chileojcodesandbox.model.ExecuteMessage;
import com.chile.chileojcodesandbox.model.JudgeInfo;
import com.chile.chileojcodesandbox.security.DefaultSecurity;
import com.chile.chileojcodesandbox.service.CodeSandbox;
import com.chile.chileojcodesandbox.util.ProcessUtil;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;


/**
 * java代码沙箱实现
 */
@Service
@Slf4j
public class JavaCodeSandboxImpl implements CodeSandbox {

    /**
     * 全局代码目录
     */
    public static final String GLOBAL_CODE_DIR_NAME = "tmpCode";

    /**
     * 全局java文件名
     */
    public static final String GLOBAL_JAVA_CLASS_NAME = "Main.java";

    /**
     * 安全管理类名
     */
    public static final String SECURITY_MANAGER_CLASS_NAME = "MySecurityManager";

    /**
     * 安全管理类路径
     */
    public static final String SECURITY_MANAGER_PATH = "D:\\Workspace\\JavaProjects\\ChileOJ\\chileoj-code-sandbox\\src\\main\\resources\\security";
    /**
     * 词汇黑名单
     */
    public static final List<String> blackList = Arrays.asList("File", "exec");

    /**
     * 字典树
     */
    public static WordTree WORD_TREE = null;

    static {
        WORD_TREE = new WordTree();
        WORD_TREE.addWords(blackList);
    }

    /**
     * 执行代码
     * @param executeCodeRequest
     * @return
     */
    @Override
    public ExecuteCodeResponse executeCode(ExecuteCodeRequest executeCodeRequest) {
        log.info("代码沙箱开始执行代码");
        System.setSecurityManager(new DefaultSecurity()); // 设置安全管理器
        /**
         * 1. 将用户代码保存为文件
         */
        // 获取请求参数
        List<String> inputList = executeCodeRequest.getInputList();
        String code = executeCodeRequest.getCode();
        String language = executeCodeRequest.getLanguage();

        String userDir = System.getProperty("user.dir"); // 获取当前用户目录
        String globalCodePathName = userDir + File.separator + GLOBAL_CODE_DIR_NAME; // 全局代码路径

        FoundWord foundWord = WORD_TREE.matchWord(code); // 匹配代码中是否包含黑名单单词
        if (foundWord != null) {
            log.info("包含敏感词：{}", foundWord.getWord());
            return ExecuteCodeResponse.builder()
                    .message("包含敏感词")
                    .judgeInfo(null)
                    .outputList(new ArrayList<>())
                    .status(2) // 编译错误
                    .build();
        }

        // 将用户代码隔离存储
        String userCodeParentPath = globalCodePathName + File.separator + UUID.randomUUID(); // 用户代码路径
        String userCodePath = userCodeParentPath + File.separator + GLOBAL_JAVA_CLASS_NAME; // 用户代码文件路径
        File userCodeFile = FileUtil.writeString(code, userCodePath, StandardCharsets.UTF_8);// 将代码写入文件

        /**
         * 2. 编译代码文件，生成class文件
         */
        String command = String.format("javac -encoding utf-8 %s", userCodeFile.getAbsolutePath()); // 编译命令
        try {
            Process process = Runtime.getRuntime().exec(command);// 执行编译命令，得到一个Process对象
            ExecuteMessage executeMessage = ProcessUtil.runProcessAndGetMessage(process, "编译");// 运行编译命令，并获取编译信息
            System.out.println("编译结果 = " + executeMessage.getMessage());
            // 判断编译结果
            if (executeMessage.getExitValue() != 0) {
                System.out.println("编译错误 = " + executeMessage.getErrorMessage());
                return ExecuteCodeResponse.builder()
                        .message(executeMessage.getErrorMessage())
                        .judgeInfo(JudgeInfo.builder()
                                .time(0L)
                                .memory(0L)
                                .message(executeMessage.getErrorMessage())
                                .build())
                        .outputList(new ArrayList<>())
                        .build();
            }
        } catch (IOException e) {
            return getErrorResponse(e);
        }

        /**
         * 3. 运行代码，获取输出结果
         */
        List<String> outputList = new ArrayList<>();
        long maxTime = 0L;
        long maxMemory = 0L;
        ExecuteCodeResponse response = new ExecuteCodeResponse(); // 创建响应对象
        for (String inputArgs : inputList) {
            String runCommand = String.format("java -Dfile.encoding=utf-8 -cp %s;%s -Djava.security.manager MySecurityManager Main %s",
                    userCodeParentPath, SECURITY_MANAGER_PATH, inputArgs); // 运行命令
            try {
                Process process = Runtime.getRuntime().exec(runCommand);
                //ExecuteMessage executeMessage = ProcessUtil.runProcessAndGetMessage(process, "运行"); // 运行代码，并获取运行信息
                ExecuteMessage executeMessage = ProcessUtil.runInteractProcessAndGetMessage(process, "运行", inputArgs);
                log.info("运行结果 = " + executeMessage.getMessage());
                if (executeMessage.getExitValue() != 0) {
                    log.info("运行错误 = " + executeMessage.getErrorMessage());
                    return ExecuteCodeResponse.builder()
                            .outputList(new ArrayList<>())
                            .status(3) // 运行错误
                            .judgeInfo(JudgeInfo.builder()
                                    .time(executeMessage.getTime())
                                    .memory(maxMemory)
                                    .message(executeMessage.getErrorMessage())
                                    .build())
                            .build();
                }
                maxTime = Math.max(executeMessage.getTime(), maxTime);
                // 获取正常输出
                String output = executeMessage.getMessage().trim();
                outputList.add(output);
                log.info("输入参数：{}，输出结果：{}" + "\n", inputArgs, output);
            } catch (IOException e) {
                return getErrorResponse(e);
            }

        }
        log.info("代码沙箱执行代码结束");
        response.setOutputList(outputList);
        response.setStatus(1);
        response.setMessage("Accept");
        response.setJudgeInfo(JudgeInfo.builder()
                .time(maxTime)
                .memory(maxMemory)
                .message("Accept") // TODO:需要使用第三方api获取
                .build()
        );
        System.out.println("response = " + response);

        if (userCodeParentPath != null) {
            boolean del = FileUtil.del(userCodeParentPath);
            if (!del) {
                log.error("删除目录失败");
            }
            log.info("删除目录成功");
        }
        return response;
    }

    /**
     * 获取错误响应
     */
    private ExecuteCodeResponse getErrorResponse(Exception e) {
        log.error("代码执行异常", e);
        return ExecuteCodeResponse.builder()
                .outputList(new ArrayList<>())
                .status(0) // 0表示系统错误
                .message("系统错误：" + e.getMessage())
                .judgeInfo(JudgeInfo.builder()
                        .message("System Error")
                        .time(0L)
                        .memory(0L)
                        .build())
                .build();
    }

    /**
     * 获取错误响应（根据错误信息）
     */
    private ExecuteCodeResponse getErrorResponse(ExecuteMessage executeMessage) {
        return ExecuteCodeResponse.builder()
                .outputList(new ArrayList<>())
                .status(2)
                .message(executeMessage.getErrorMessage())
                .judgeInfo(JudgeInfo.builder()
                        .message("Error")
                        .time(0L)
                        .memory(0L)
                        .build())
                .build();
    }

    public static void main(String[] args) {
        // 测试代码
        // 0. 获取code
        String code = ResourceUtil.readStr("testcode/simplecompute/Main.java", StandardCharsets.UTF_8);
        // 1. 创建java代码沙箱实现对象
        com.chile.chileojcodesandbox.service.impl.JavaCodeSandboxImpl javaCodeSandbox = new com.chile.chileojcodesandbox.service.impl.JavaCodeSandboxImpl();
        // 2. 创建执行代码的请求参数
        ExecuteCodeRequest executeCodeRequest = ExecuteCodeRequest.builder()
                .inputList(Arrays.asList("1 2", "3 4", "5 6"))
                .language("java")
                .code(code)
                .build();
        ExecuteCodeResponse executeCodeResponse = javaCodeSandbox.executeCode(executeCodeRequest);
        System.out.println("executeCodeResponse = " + executeCodeResponse);
    }
}
