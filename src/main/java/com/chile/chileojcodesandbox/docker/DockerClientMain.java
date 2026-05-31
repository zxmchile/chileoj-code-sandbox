package com.chile.chileojcodesandbox.docker;

import com.github.dockerjava.api.DockerClient;
import com.github.dockerjava.api.command.*;
import com.github.dockerjava.api.model.Container;
import com.github.dockerjava.api.model.Frame;
import com.github.dockerjava.api.model.PullResponseItem;
import com.github.dockerjava.core.DockerClientBuilder;
import com.github.dockerjava.core.command.LogContainerResultCallback;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.List;

/**
 * 若要实现代码沙箱：
 * 1. 保存用户代码到文件
 * 2. 编译代码（如果是解释型语言可跳过）
 * 3. 创建 Docker 容器
 * 4. 在容器中执行代码
 * 5. 收集执行结果
 * 6. 清理容器和临时文件
 */
public class DockerClientMain {
    private static final Logger log = LoggerFactory.getLogger(DockerClientMain.class);

    public static void main(String[] args) {
        DockerClient dockerClient = DockerClientBuilder.getInstance().build();
        // 镜像名称
        String image = "nginx:latest";
        // 拉取镜像
        /*try {
            PullImageCmd pullImageCmd = dockerClient.pullImageCmd(image);
            PullImageResultCallback callback = new PullImageResultCallback() {
                @Override
                public void onNext(PullResponseItem item) {
                    log.info("下载镜像：{}", item.getStatus());
                    super.onNext(item);
                }
            };
            pullImageCmd.exec(callback).awaitCompletion();
            log.info("下载完成");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt(); // 恢复中断状态
            throw new RuntimeException(e);
        } finally {
            try {
                dockerClient.close(); // 关闭客户端
            } catch (IOException e) {
                log.error("关闭DockerClient失败", e);
            }
        }*/
        // 创建容器
        CreateContainerCmd containerCmd = dockerClient.createContainerCmd(image);
        CreateContainerResponse containerResponse = containerCmd.withCmd("echo", "Hello Docker").exec();
        log.info("创建容器完成：{}", containerResponse);
        String containerId = containerResponse.getId();
        // 查看容器状态
        ListContainersCmd listContainersCmd = dockerClient.listContainersCmd();
        List<Container> containerList = listContainersCmd.withShowAll(true).exec();
        containerList.forEach(container -> log.info("容器状态：{}", container));
        // 启动容器
        dockerClient.startContainerCmd(containerId).exec();
        log.info("启动容器完成");
        // 查看容器日志
        try {
            dockerClient.logContainerCmd(containerId)
                    .withStdOut(true)
                    .withStdErr(true)
                    .exec(new LogContainerResultCallback() {
                        /**
                         * 每次接收到日志时调用
                         * @param item
                         */
                        @Override
                        public void onNext(Frame item) {
                            log.info("日志：{}", item.getPayload());
                            super.onNext(item);
                        }
                    })
                    .awaitCompletion();
        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        }
        // 删除容器
        dockerClient.removeContainerCmd(containerId).withForce(true).exec();
        log.info("删除容器完成");
        // 删除镜像
        dockerClient.removeImageCmd(image).withForce(true).exec();
        log.info("删除镜像完成");
        // 关闭客户端
        try {
            dockerClient.close();
            log.info("关闭客户端完成");
        } catch (IOException e) {
            log.error("关闭DockerClient失败", e);
        }
    }
}
