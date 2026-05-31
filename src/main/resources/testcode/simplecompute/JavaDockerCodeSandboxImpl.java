package com.chile.chileojcodesandbox;

import cn.hutool.core.date.StopWatch;
import cn.hutool.core.io.FileUtil;
import cn.hutool.core.io.resource.ResourceUtil;
import com.chile.chileojcodesandbox.model.*;
import com.chile.chileojcodesandbox.service.CodeSandbox;
import com.chile.chileojcodesandbox.util.ProcessUtil;
import com.github.dockerjava.api.DockerClient;
import com.github.dockerjava.api.async.ResultCallback;
import com.github.dockerjava.api.command.*;
import com.github.dockerjava.api.model.*;
import com.github.dockerjava.core.DockerClientBuilder;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * java代码在docker环境中执行代码
 * Docker容器安全性控制：
 * 1.超时控制：创建一个计时器，超时则终止进程
 * 2.内存限制：创建容器时，设置容器的资源限制，包括CPU、内存等
 * 3.网络安全：创建容器时禁用网络，提高安全性
 * 4.权限控制：docker已经默认开启权限控制，不需要做额外的处理，可以结合JavaSecurityManager来控制权限
 *
 */
@Service
@Slf4j
public class JavaDockerCodeSandboxImpl implements CodeSandbox {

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
     * 镜像名称
     */
    private static final String IMAGE_NAME = "openjdk:8-alpine";

    /**
     * 容器名称前缀
     */
    private static final String CONTAINER_NAME_PREFIX = "oj-java-sandbox-";

    /**
     * Docker 客户端
     */
    private static final DockerClient DOCKER_CLIENT;


    static {
        // 使用默认配置初始化 Docker 客户端
        DOCKER_CLIENT = DockerClientBuilder.getInstance().build();
        log.info("Docker 客户端初始化成功");
    }

    @Override
    public ExecuteCodeResponse executeCode(ExecuteCodeRequest executeCodeRequest) {
        log.info("代码沙箱开始执行代码");

        JudgeInfo judgeInfo = new JudgeInfo();

        List<String> inputList = executeCodeRequest.getInputList();
        String code = executeCodeRequest.getCode();

        // 为每次执行创建唯一的ID
        String executionId = UUID.randomUUID().toString();
        String containerName = CONTAINER_NAME_PREFIX + executionId;

        // 用户代码路径
        String userCodeParentPath = USER_DIR + File.separator + GLOBAL_CODE_DIR_NAME + File.separator + executionId;
        String userCodePath = userCodeParentPath + File.separator + GLOBAL_JAVA_CLASS_NAME;

        try {
            // 1. 将用户代码保存为文件
            File userCodeFile = FileUtil.writeString(code, userCodePath, StandardCharsets.UTF_8);
            log.info("代码文件已保存到：{}", userCodePath);

            // 2. 编译代码文件
            String compileCommand = String.format("javac -encoding utf-8 %s", userCodeFile.getAbsolutePath());
            Process compileProcess = Runtime.getRuntime().exec(compileCommand);
            ExecuteMessage compileMessage = ProcessUtil.runProcessAndGetMessage(compileProcess, "编译");
            log.info("编译结果：{}", compileMessage.getMessage());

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
        } catch (IOException e) {
            return getErrorResponse(e);
        }

        // 3. 创建并启动Docker容器
        String containerId = null;
        List<String> outputList = new ArrayList<>();
        long maxTime = 0L;
        long maxMemory = 0L;

        try {
            // 检查镜像是否存在，不存在则拉取
            try {
                DOCKER_CLIENT.inspectImageCmd(IMAGE_NAME).exec();
                log.info("镜像已存在：{}", IMAGE_NAME);
            } catch (Exception e) {
                log.info("开始拉取镜像：{}", IMAGE_NAME);
                DOCKER_CLIENT.pullImageCmd(IMAGE_NAME)
                        .exec(new ResultCallback.Adapter<PullResponseItem>() {
                            @Override
                            public void onNext(PullResponseItem item) {
                                log.debug("拉取进度：{}", item.getStatus());
                            }
                        })
                        .awaitCompletion();
                log.info("镜像拉取完成");
            }

            // 创建容器配置
            HostConfig hostConfig = HostConfig.newHostConfig()
                    .withCpuCount(1L)
                    .withMemory(256 * 1024 * 1024L) // 256MB内存限制
                    .withMemorySwap(0L) // 禁止使用交换空间
                    .withBinds(new Bind(userCodeParentPath, new Volume("/app")))
                    .withNetworkMode("none"); // 禁用网络，提高安全性

            // 创建容器
            CreateContainerCmd createContainerCmd = DOCKER_CLIENT.createContainerCmd(IMAGE_NAME)
                    .withName(containerName)
                    .withHostConfig(hostConfig)
                    .withCmd("tail", "-f", "/dev/null")
                    .withAttachStdin(false)
                    .withAttachStdout(false)
                    .withAttachStderr(false)
                    .withNetworkDisabled(true) // 禁用网络
                    .withReadonlyRootfs( true) // 用户在根目录只有读权限
                    .withTty(false);

            CreateContainerResponse containerResponse = createContainerCmd.exec();
            containerId = containerResponse.getId();
            log.info("容器创建成功，ID：{}", containerId);

            // 启动容器
            DOCKER_CLIENT.startContainerCmd(containerId).exec();
            log.info("容器启动命令已发送");

            // 等待容器完全启动
            if (!waitForContainerRunning(containerId, 10)) {
                throw new RuntimeException("容器未能正常启动");
            }

            log.info("容器已成功运行");

            // 4. 执行代码（处理每个输入）
            for (int i = 0; i < inputList.size(); i++) {
                String input = inputList.get(i);
                log.info("执行第{}个测试用例，输入：{}", i + 1, input);
                ContainerExecuteResult containerExecuteResult = executeCodeInContainer(containerId, input);
                if (containerExecuteResult.getTime()!= null) {
                    maxTime = Math.max(maxTime, containerExecuteResult.getTime());
                }
                if (containerExecuteResult.getMemory() != null) {
                    maxMemory = Math.max(maxMemory, containerExecuteResult.getMemory());
                }
                String output = containerExecuteResult.getOutput();
                outputList.add(output);

                log.info("输出：{}", output);
            }

            // 5. 构建成功响应
            return ExecuteCodeResponse.builder()
                    .outputList(outputList)
                    .status(1) // 1表示成功
                    .message("执行成功")
                    .judgeInfo(JudgeInfo.builder()
                            .time(maxTime)
                            .memory(maxMemory)
                            .message("Success")
                            .build())
                    .build();

        } catch (Exception e) {
            log.error("Docker执行异常", e);
            return getErrorResponse(e);
        } finally {
            // 6. 清理资源
            cleanupResources(containerId, userCodeParentPath);
        }
    }

    /**
     * 在容器中执行代码
     */
    private ContainerExecuteResult executeCodeInContainer(String containerId, String input) throws Exception {
        // 创建执行命令
        ExecCreateCmdResponse execCreateCmdResponse = DOCKER_CLIENT.execCreateCmd(containerId)
                .withCmd("sh", "-c", "echo '" + input.replace("'", "'\\''") + "' | java -cp /app Main")
                .withAttachStdout(true)
                .withAttachStderr(true)
                .exec();

        String execId = execCreateCmdResponse.getId();
        log.info("创建执行命令，execId：{}", execId);

        // 用于收集输出
        final StringBuilder outputBuilder = new StringBuilder();
        final StringBuilder errorOutputBuilder = new StringBuilder();
        final CountDownLatch latch = new CountDownLatch(1);

        // 创建计时器
        StopWatch stopWatch = new StopWatch();
        stopWatch.start();

        // 执行命令并获取结果
        DOCKER_CLIENT.execStartCmd(execId)
                .exec(new ResultCallback.Adapter<Frame>() {
                    @Override
                    public void onNext(Frame frame) {
                        String payload = new String(frame.getPayload(), StandardCharsets.UTF_8);
                        if (StreamType.STDERR.equals(frame.getStreamType())) {
                            errorOutputBuilder.append(payload);
                            log.error("错误输出：{}", payload);
                        } else if (StreamType.STDOUT.equals(frame.getStreamType())) {
                            outputBuilder.append(payload);
                            log.debug("标准输出：{}", payload);
                        }
                    }

                    @Override
                    public void onComplete() {
                        latch.countDown();
                    }

                    @Override
                    public void onError(Throwable throwable) {
                        log.error("执行出错", throwable);
                        errorOutputBuilder.append(throwable.getMessage());
                        latch.countDown();
                    }
                });

        // 等待执行完成，设置超时时间
        if (!latch.await(10, TimeUnit.SECONDS)) {
            stopWatch.stop();
            return ContainerExecuteResult.builder()
                    .output("")
                    .errorOutput("代码执行超时")
                    .time(stopWatch.getTotalTimeMillis())
                    .memory(0L)
                    .exitCode(-1)
                    .build();
        }

        // 停止计时
        stopWatch.stop();
        long executionTime = stopWatch.getTotalTimeMillis();
        log.info("代码执行时间：{} ms", executionTime);

        String output = outputBuilder.toString().trim();
        String errorOutput = errorOutputBuilder.toString().trim();

        // TODO:先获取容器状态以估算内存使用，后续使用容器API获取准确内存使用
        Long memoryUsage = getContainerMemoryUsage(containerId);

        // 确定退出码
        Integer exitCode = 0;
        if (errorOutput != null && !errorOutput.isEmpty()) {
            exitCode = 1;
        }

        return ContainerExecuteResult.builder()
                .output(output)
                .errorOutput(errorOutput)
                .time(executionTime)
                .memory(memoryUsage)
                .exitCode(exitCode)
                .build();
    }

    /**
     * 等待容器进入运行状态
     */
    private boolean waitForContainerRunning(String containerId, int maxRetries) throws InterruptedException {
        for (int i = 0; i < maxRetries; i++) {
            try {
                InspectContainerResponse response = DOCKER_CLIENT.inspectContainerCmd(containerId).exec();
                Boolean running = response.getState().getRunning();
                if (running != null && running) {
                    return true;
                }
                log.info("等待容器启动... {}/{}", i + 1, maxRetries);
            } catch (Exception e) {
                log.warn("检查容器状态失败：{}", e.getMessage());
            }
            Thread.sleep(1000);
        }
        return false;
    }

    /**
     * 获取容器内存使用情况
     */
    private Long getContainerMemoryUsage(String containerId) {
        final Long[] memory = {0L};
        final Boolean[] received = {false};
        StatsCmd statsCmd = DOCKER_CLIENT.statsCmd(containerId);
        try {
            // 创建一个CountDownLatch，用于等待统计信息返回
            CountDownLatch latch = new CountDownLatch(1);

            statsCmd.exec(new ResultCallback<Statistics>() {
                @Override
                public void onStart(Closeable closeable) {

                }

                @Override
                public void onNext(Statistics object) {
                    memory[0] = Math.max(memory[0], object.getMemoryStats().getUsage());
                    received[0] = true;
                    // 通知主线程
                    latch.countDown();
                }

                @Override
                public void onError(Throwable throwable) {

                }

                @Override
                public void onComplete() {

                }

                @Override
                public void close() throws IOException {

                }
            });
            // 这里可以获取更详细的统计信息
            if (!latch.await(2, TimeUnit.SECONDS)) {
                log.warn("获取容器内存使用超时");
                return 0L;
            }
            Long memoryInKB = memory[0] / 1024;
            log.info("容器内存使用：{} KB，（原始：{}）", memoryInKB, memory[0]);
            // 由于Docker Java API的限制，我们返回一个估算值
            // 在实际生产中，你可能需要解析stats输出来获取准确的内存使用
            return memoryInKB; // 暂时返回0，后续可以完善
        } catch (Exception e) {
            log.warn("获取容器内存使用失败：{}", e.getMessage());
            return 0L;
        } finally {
            statsCmd.close();
        }
    }

    /**
     * 清理资源
     */
    private void cleanupResources(String containerId, String codePath) {
        if (containerId != null) {
            try {
                // 停止容器
                try {
                    DOCKER_CLIENT.stopContainerCmd(containerId)
                            .withTimeout(2)
                            .exec();
                    log.info("容器已停止：{}", containerId);
                } catch (Exception e) {
                    log.warn("停止容器失败（可能已经停止）：{}", e.getMessage());
                }

                // 删除容器
                try {
                    DOCKER_CLIENT.removeContainerCmd(containerId)
                            .withForce(true)
                            .withRemoveVolumes(true)
                            .exec();
                    log.info("容器已删除：{}", containerId);
                } catch (Exception e) {
                    log.error("删除容器失败：{}", e.getMessage());
                }
            } catch (Exception e) {
                log.error("清理容器失败", e);
            }
        }

        // 删除临时文件
        if (codePath != null) {
            try {
                Thread.sleep(500); // 等待文件释放
                FileUtil.del(codePath);
                log.info("临时文件已清理：{}", codePath);
            } catch (Exception e) {
                log.error("清理临时文件失败：{}", e.getMessage());
            }
        }
    }

    /**
     * 获取错误响应
     */
    private ExecuteCodeResponse getErrorResponse(Exception e) {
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

    public static void main(String[] args) {
        String code = ResourceUtil.readStr("testcode/simplecompute/Main.java", StandardCharsets.UTF_8);

        com.chile.chileojcodesandbox.service.impl.JavaDockerCodeSandboxImpl javaCodeSandbox = new com.chile.chileojcodesandbox.service.impl.JavaDockerCodeSandboxImpl();

        ExecuteCodeRequest executeCodeRequest = ExecuteCodeRequest.builder()
                .inputList(Arrays.asList("1 2", "3 4", "5 6"))
                .language("java")
                .code(code)
                .build();

        ExecuteCodeResponse executeCodeResponse = javaCodeSandbox.executeCode(executeCodeRequest);
        log.info("最终响应：{}", executeCodeResponse);
    }
}