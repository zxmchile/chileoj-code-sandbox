package com.chile.chileojcodesandbox.util;

import cn.hutool.core.date.StopWatch;
import com.chile.chileojcodesandbox.model.ExecuteMessage;
import lombok.extern.slf4j.Slf4j;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;

/**
 * 进程工具类
 */
@Slf4j
public class ProcessUtil {

    /**
     * 运行进程并获取信息
     * @param process
     * @param operateType
     * @return
     */
    public static ExecuteMessage runProcessAndGetMessage(Process process, String operateType) {
        ExecuteMessage executeMessage = new ExecuteMessage();

        try {
            // 先读取标准输出流
            StringBuilder outputStringBuilder = new StringBuilder();
            // 创建缓冲区
            BufferedReader outputReader = new BufferedReader(new InputStreamReader(process.getInputStream()));
            String outputLine;
            while ((outputLine = outputReader.readLine()) != null) {
                outputStringBuilder.append(outputLine).append("\n");
            }

            // 读取错误输出流
            StringBuilder errorStringBuilder = new StringBuilder();
            BufferedReader errorReader = new BufferedReader(new InputStreamReader(process.getErrorStream()));
            String errorLine;
            while ((errorLine = errorReader.readLine()) != null) {
                errorStringBuilder.append(errorLine).append("\n");
            }

            // 等待进程结束
            int exitValue = process.waitFor();

            // 设置返回信息
            executeMessage.setExitValue(exitValue);
            executeMessage.setMessage(outputStringBuilder.toString());
            executeMessage.setErrorMessage(errorStringBuilder.toString());

            if (exitValue != 0) {
                log.error("{}失败，错误信息：{}", operateType, errorStringBuilder.toString());
            } else {
                log.info("{}成功", operateType);
            }

        } catch (IOException | InterruptedException e) {
            log.error("{}异常", operateType, e);
            executeMessage.setExitValue(-1);
            executeMessage.setErrorMessage(e.getMessage());
        }

        return executeMessage;

    }

    /**
     * 运行进程并获取信息
     * @param process
     * @return
     */
    public static ExecuteMessage runInteractProcessAndGetMessage(Process process, String operateType, String args) {
        ExecuteMessage executeMessage = new ExecuteMessage();

        try {
            StopWatch stopWatch = new StopWatch(); // 创建计时器
            stopWatch.start(); // 开始计时
            // 先创建输出流
            OutputStreamWriter outputStreamWriter = new OutputStreamWriter(process.getOutputStream());
            // 先向终端写入参数
            outputStreamWriter.write(args + "\n"); // 输入参数
            // 刷新输出流（相当于回车执行）
            outputStreamWriter.flush(); // 刷新输出流

            // 读取标准输出流
            StringBuilder outputStringBuilder = new StringBuilder();
            // 创建缓冲区
            BufferedReader outputReader = new BufferedReader(new InputStreamReader(process.getInputStream()));
            String outputLine;
            while ((outputLine = outputReader.readLine()) != null) {
                outputStringBuilder.append(outputLine);
            }

            // 读取错误输出流
            StringBuilder errorStringBuilder = new StringBuilder();
            BufferedReader errorReader = new BufferedReader(new InputStreamReader(process.getErrorStream()));
            String errorLine;
            while ((errorLine = errorReader.readLine()) != null) {
                errorStringBuilder.append(errorLine);
            }

            // 等待进程结束
            int exitValue = process.waitFor();

            stopWatch.stop();
            log.info("{}时间：{}", operateType, stopWatch.getTotalTimeMillis());

            // 设置返回信息
            executeMessage.setExitValue(exitValue);
            executeMessage.setMessage(outputStringBuilder.toString().trim());
            executeMessage.setErrorMessage(errorStringBuilder.toString().trim());
            executeMessage.setTime(stopWatch.getTotalTimeMillis());

            if (exitValue != 0) {
                log.error("{}失败，错误信息：{}", operateType, errorStringBuilder.toString());
            } else {
                log.info("{}成功", operateType);
            }

        } catch (IOException | InterruptedException e) {
            log.error("{}异常", operateType, e);
            executeMessage.setExitValue(-1);
            executeMessage.setErrorMessage(e.getMessage());
        }

        return executeMessage;
    }
}
