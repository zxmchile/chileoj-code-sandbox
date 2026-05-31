package com.chile.chileojcodesandbox.service.impl;

import cn.hutool.core.date.StopWatch;
import com.chile.chileojcodesandbox.model.*;
import com.chile.chileojcodesandbox.service.template.JavaCodeSandboxTemplate;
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
import java.util.List;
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
public class JavaDockerCodeSandboxImpl extends JavaCodeSandboxTemplate {
    /**
     * 镜像名称
     */
    private static final String IMAGE_NAME = "openjdk:8-jre-alpine";

    /**
     * 容器名称前缀
     */
    private static final String CONTAINER_NAME_PREFIX = "oj-java-sandbox-";

    /**
     * Docker 客户端
     */
    private static final DockerClient DOCKER_CLIENT;

    static {
        DOCKER_CLIENT = DockerClientBuilder.getInstance().build();
        log.info("Docker 客户端初始化成功");
    }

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
     * 3.初始化运行环境（Docker容器初始化）
     * @param userCodeFile 代码文件
     * @return
     * @throws Exception
     */
    @Override
    protected String initExecutionEnvironment(File userCodeFile) throws Exception {
        String userCodeParentPath = userCodeFile.getParent();
        String executionId = userCodeFile.getParentFile().getName();

//        // 检查镜像是否存在，不存在则拉取
//        try {
//            DOCKER_CLIENT.inspectImageCmd(IMAGE_NAME).exec();
//            log.info("镜像已存在：{}", IMAGE_NAME);
//        } catch (Exception e) {
//            log.info("开始拉取镜像：{}", IMAGE_NAME);
//            DOCKER_CLIENT.pullImageCmd(IMAGE_NAME)
//                    .exec(new ResultCallback.Adapter<PullResponseItem>() {
//                        @Override
//                        public void onNext(PullResponseItem item) {
//                            log.debug("拉取进度：{}", item.getStatus());
//                        }
//                    })
//                    .awaitCompletion();
//            log.info("镜像拉取完成");
//        }

        // 创建容器配置
        HostConfig hostConfig = HostConfig.newHostConfig()
                .withCpuCount(1L)
                .withMemory(256 * 1024 * 1024L) // 256MB内存限制
                .withMemorySwap(0L) // 禁止使用交换空间
                .withBinds(new Bind(userCodeParentPath, new Volume("/app")))
                .withNetworkMode("none"); // 禁用网络

        // 创建容器
        CreateContainerCmd createContainerCmd = DOCKER_CLIENT.createContainerCmd(IMAGE_NAME)
                .withName(CONTAINER_NAME_PREFIX + executionId)
                .withHostConfig(hostConfig)
                .withCmd("tail", "-f", "/dev/null")
                .withAttachStdin(false)
                .withAttachStdout(false)
                .withAttachStderr(false)
                .withNetworkDisabled(true)
                .withReadonlyRootfs(true)
                .withTty(false);

        CreateContainerResponse containerResponse = createContainerCmd.exec();
        String containerId = containerResponse.getId();
        log.debug("容器创建成功，ID：{}", containerId);

        // 启动容器
        DOCKER_CLIENT.startContainerCmd(containerId).exec();

//        // 等待容器完全启动
//        if (!waitForContainerRunning(containerId, 3)) {
//            throw new RuntimeException("容器未能正常启动");
//        }

        log.debug("容器已成功运行");
        return containerId;
    }

    /**
     * 4.运行代码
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

        try {
            for (int i = 0; i < inputList.size(); i++) {
                String input = inputList.get(i);
                log.info("执行第{}个测试用例，输入：{}", i + 1, input);

                ContainerExecuteResult containerExecuteResult = executeCodeInContainer(containerId, input);

                if (containerExecuteResult.getTime() != null) {
                    maxTime = Math.max(maxTime, containerExecuteResult.getTime());
                }
                if (containerExecuteResult.getMemory() != null) {
                    maxMemory = Math.max(maxMemory, containerExecuteResult.getMemory());
                }

                String output = containerExecuteResult.getOutput();
                outputList.add(output);
                log.info("输出：{}", output);
            }

            return ExecuteCodeResponse.builder()
                    .outputList(outputList)
                    .status(1)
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
        }
    }

    /**
     * 在容器中执行代码
     */
    private ContainerExecuteResult executeCodeInContainer(String containerId, String input) throws Exception {
        ExecCreateCmdResponse execCreateCmdResponse = DOCKER_CLIENT.execCreateCmd(containerId)
                .withCmd("sh", "-c", "java -cp /app Main " + input)
                .withAttachStdout(true)
                .withAttachStderr(true)
                .exec();

        String execId = execCreateCmdResponse.getId();

        final StringBuilder outputBuilder = new StringBuilder();
        final StringBuilder errorOutputBuilder = new StringBuilder();
        final CountDownLatch latch = new CountDownLatch(1);

        StopWatch stopWatch = new StopWatch();
        stopWatch.start();

        DOCKER_CLIENT.execStartCmd(execId)
                .exec(new ResultCallback.Adapter<Frame>() {
                    @Override
                    public void onNext(Frame frame) {
                        String payload = new String(frame.getPayload(), StandardCharsets.UTF_8);
                        if (StreamType.STDERR.equals(frame.getStreamType())) {
                            errorOutputBuilder.append(payload);
                        } else if (StreamType.STDOUT.equals(frame.getStreamType())) {
                            outputBuilder.append(payload);
                        }
                    }

                    @Override
                    public void onComplete() {
                        latch.countDown();
                    }

                    @Override
                    public void onError(Throwable throwable) {
                        errorOutputBuilder.append(throwable.getMessage());
                        latch.countDown();
                    }
                });

        if (!latch.await(3, TimeUnit.SECONDS)) {
            stopWatch.stop();
            return ContainerExecuteResult.builder()
                    .output("")
                    .errorOutput("代码执行超时")
                    .time(stopWatch.getTotalTimeMillis())
                    .memory(0L)
                    .exitCode(-1)
                    .build();
        }

        stopWatch.stop();
        long executionTime = stopWatch.getTotalTimeMillis();

        String output = outputBuilder.toString().trim();
        String errorOutput = errorOutputBuilder.toString().trim();

        Long memoryUsage = getContainerMemoryUsage(containerId);

        Integer exitCode = (errorOutput != null && !errorOutput.isEmpty()) ? 1 : 0;

        return ContainerExecuteResult.builder()
                .output(output)
                .errorOutput(errorOutput)
                .time(executionTime)
                .memory(memoryUsage)
                .exitCode(exitCode)
                .build();
    }

    /**
     * 5.清理资源
     * @param containerId 容器ID
     * @param userCodeFile 代码文件
     */
    @Override
    protected void cleanupResources(String containerId, File userCodeFile) {
        // 清理Docker容器
        if (containerId != null) {
            try {
                DOCKER_CLIENT.removeContainerCmd(containerId)
                        .withForce(true)
                        .withRemoveVolumes(true)
                        .exec();
            } catch (Exception e) {
                log.error("清理容器失败", e);
            }
        }
        // 调用父类清理文件
        super.cleanupResources(containerId, userCodeFile);
    }

    @Override
    protected ExecuteCodeResponse getErrorResponse(Exception e) {
        return super.getErrorResponse(e);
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
            Thread.sleep(200);
        }
        return false;
    }

    /**
     * 获取容器内存使用情况
     */
    private Long getContainerMemoryUsage(String containerId) {
        final Long[] memory = {0L};
        StatsCmd statsCmd = DOCKER_CLIENT.statsCmd(containerId);
        try {
            CountDownLatch latch = new CountDownLatch(1);

            statsCmd.exec(new ResultCallback<Statistics>() {
                @Override
                public void onStart(Closeable closeable) {}

                @Override
                public void onNext(Statistics object) {
                    memory[0] = Math.max(memory[0], object.getMemoryStats().getUsage());
                    latch.countDown();
                }

                @Override
                public void onError(Throwable throwable) {}

                @Override
                public void onComplete() {}

                @Override
                public void close() throws IOException {}
            });

            if (!latch.await(2, TimeUnit.SECONDS)) {
                log.warn("获取容器内存使用超时");
                return 0L;
            }

            Long memoryInKB = memory[0] / 1024;
            log.info("容器内存使用：{} KB", memoryInKB);
            return memoryInKB;
        } catch (Exception e) {
            log.warn("获取容器内存使用失败：{}", e.getMessage());
            return 0L;
        } finally {
            statsCmd.close();
        }
    }
}