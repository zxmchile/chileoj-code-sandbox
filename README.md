# ChileOJ Code Sandbox

基于 Spring Boot 的在线判题代码沙箱服务，支持在 **Docker 容器** 或 **Ubuntu 本地环境** 中安全地编译和运行用户提交的代码。

---

## 目录

- [功能特性](#功能特性)
- [技术栈](#技术栈)
- [架构设计](#架构设计)
- [快速开始](#快速开始)
- [API 接口](#api-接口)
- [安全机制](#安全机制)
- [项目结构](#项目结构)
- [配置说明](#配置说明)
- [许可证](#许可证)

---

## 功能特性

- **双模式执行**：支持 Docker 容器隔离执行和 Ubuntu 原生本地执行两种沙箱模式
- **Java 代码编译运行**：接收用户提交的 Java 源代码，自动编译并运行
- **多测试用例批量执行**：支持传入多组输入，分别执行并收集每组的输出结果
- **资源限制**（Docker 模式）：CPU 限制、内存限制（256MB）、禁止网络访问、只读文件系统
- **安全防护**：
  - 基于字典树（DFA）的代码黑名单关键词检测
  - Docker 容器级别隔离（网络隔离、资源限制、只读根文件系统）
  - Java SecurityManager 权限管控（原生模式）
- **执行信息收集**：记录每次执行的耗时（ms）和内存消耗（KB）
- **工厂模式 + 模板方法模式**：高扩展性，可方便接入更多语言支持
- **接口鉴权**：请求头认证机制，防止未授权访问

---

## 技术栈

| 技术 | 说明 |
|------|------|
| **Java 8** | 开发语言 |
| **Spring Boot 2.7.14** | 后端框架 |
| **Spring Web** | RESTful API |
| **Docker Java SDK 3.4.0** | Docker 容器管理 |
| **Hutool 5.8.42** | 工具类库（DFA 敏感词检测、文件操作等） |
| **Lombok** | 简化 POJO 代码 |
| **Maven** | 项目构建管理 |

---

## 架构设计

### 设计模式

项目采用 **模板方法模式** + **工厂模式** 的组合设计：

```
CodeSandbox (接口)
    └── JavaCodeSandboxTemplate (抽象模板类，定义算法骨架)
            ├── JavaCodeSandboxImpl (原生本地执行)
            └── JavaDockerCodeSandboxImpl (Docker 容器隔离执行)
```

### 执行流程

```
用户请求 → Controller 鉴权 → Factory 获取沙箱实例 → 执行流程：
    ┌──────────────────────────────────────────────────────┐
    │  1. 前置校验（黑名单敏感词检测）                        │
    │  2. 保存用户代码为文件（UUID 目录）                     │
    │  3. 编译代码（javac）                                  │
    │  4. 初始化执行环境（Docker 创建容器 / 原生直接运行）     │
    │  5. 逐条运行测试用例，收集输出、耗时、内存               │
    │  6. 清理资源（删除容器、删除临时文件）                   │
    └──────────────────────────────────────────────────────┘
```

### Docker 容器配置

| 配置项 | 值 | 说明 |
|--------|-----|------|
| 基础镜像 | `openjdk:8-jre-alpine` | 轻量级 Java 运行环境 |
| CPU | 1 核 | 限制 CPU 使用 |
| 内存 | 256MB | 限制内存使用 |
| 交换空间 | 0 | 禁止使用 swap |
| 网络 | `none` | 完全禁用网络 |
| 根文件系统 | 只读 | 防止写入系统文件 |

---

## 快速开始

### 环境要求

- **JDK 8+**
- **Maven 3.6+**
- **Docker**（Docker 模式需要，原生模式不需要）
- **Ubuntu 操作系统**（原生模式需要在 Ubuntu 环境下运行）

### 1. 克隆项目

```bash
git clone <your-repo-url>
cd chileoj-code-sandbox
```

### 2. 修改配置

编辑 `src/main/resources/application.yml`：

```yaml
spring:
  application:
    name: chileoj-code-sandbox

server:
  port: 8090
```

### 3. 编译打包

```bash
mvn clean package -DskipTests
```

### 4. 启动服务

```bash
java -jar target/chileoj-code-sandbox-0.0.1-SNAPSHOT.jar
```

或使用 Maven：

```bash
mvn spring-boot:run
```

### 5. 验证

```bash
curl http://localhost:8090/main/health
# 返回: Health Check OK!
```

---

## API 接口

### 健康检查

```
GET /main/health
```

**响应示例：**

```
Health Check OK!
```

---

### 执行代码

```
POST /main/executeCode
```

**请求头：**

| Header | 值 | 说明 |
|--------|------|------|
| `auth` | `secret` | 鉴权密钥，必填 |
| `Content-Type` | `application/json` | 请求体类型 |

**请求体（JSON）：**

```json
{
    "code": "public class Main {\n    public static void main(String[] args) {\n        int a = Integer.parseInt(args[0]);\n        int b = Integer.parseInt(args[1]);\n        System.out.println(a + b);\n    }\n}",
    "language": "java",
    "sandboxType": "docker",
    "inputList": [
        "1 2",
        "10 20"
    ]
}
```

| 字段 | 类型 | 必填 | 说明 |
|------|------|------|------|
| `code` | String | 是 | 用户提交的 Java 源代码（类名必须为 `Main`） |
| `language` | String | 是 | 编程语言（当前仅支持 `java`） |
| `sandboxType` | String | 否 | 沙箱类型：`docker`（默认）/ `native` |
| `inputList` | List\<String\> | 是 | 测试用例输入参数列表，每个元素作为 `main` 方法的 `args` 参数 |

**响应体（JSON）：**

```json
{
    "outputList": ["3", "30"],
    "status": 1,
    "message": "执行成功",
    "judgeInfo": {
        "message": "Success",
        "memory": 25600,
        "time": 125
    }
}
```

| 字段 | 类型 | 说明 |
|------|------|------|
| `outputList` | List\<String\> | 每个测试用例的标准输出结果 |
| `status` | Integer | 执行状态：`1`（成功）、`2`（编译错误/敏感词拦截）、`-1`（鉴权失败） |
| `message` | String | 状态描述信息 |
| `judgeInfo.message` | String | 判题信息描述 |
| `judgeInfo.memory` | Long | 最大内存消耗（KB） |
| `judgeInfo.time` | Long | 最大执行耗时（ms） |

---

## 安全机制

### 1. 接口鉴权

所有执行接口需携带 `auth` 请求头，值为 `secret`，否则返回 403。

### 2. 代码黑名单检测

使用 Hutool 的 **DFA（字典树）** 算法对用户提交的代码进行敏感词扫描，默认黑名单：

- `File` — 防止文件操作
- `exec` — 防止执行系统命令

若检测到黑名单关键词，直接拒绝执行并返回错误信息。

### 3. Docker 容器隔离（Docker 模式）

- **网络隔离**：`--network=none`，完全禁止容器网络访问
- **内存限制**：最多使用 256MB 内存，禁止使用交换空间
- **CPU 限制**：最多使用 1 个 CPU 核心
- **只读根文件系统**：`ReadonlyRootfs=true`，防止恶意写入
- **超时控制**：执行命令时等待结果，避免死循环资源占用

### 4. SecurityManager（原生模式）

在原生模式下，通过 `SecurityManager` 对用户代码的权限进行管控，限制危险操作。

---

## 项目结构

```
chileoj-code-sandbox/
├── src/main/java/com/chile/chileojcodesandbox/
│   ├── ChileojCodeSandboxApplication.java  # Spring Boot 启动类
│   ├── controller/
│   │   └── MainController.java             # REST API 控制器
│   ├── docker/
│   │   └── DockerClientMain.java           # Docker 客户端测试类
│   ├── factory/
│   │   └── CodeSandboxFactory.java         # 沙箱工厂（工厂模式）
│   ├── model/
│   │   ├── ExecuteCodeRequest.java         # 执行代码请求模型
│   │   ├── ExecuteCodeResponse.java        # 执行代码响应模型
│   │   ├── ExecuteMessage.java             # 执行消息模型
│   │   ├── JudgeInfo.java                  # 判题信息模型
│   │   ├── ContainerExecuteResult.java     # 容器执行结果模型
│   │   └── SandboxType.java                # 沙箱类型枚举
│   ├── security/
│   │   ├── DefaultSecurity.java            # 默认安全管理器
│   │   └── MySecurityManager.java          # 自定义安全管理器
│   ├── service/
│   │   ├── CodeSandbox.java                # 沙箱服务接口
│   │   ├── template/
│   │   │   └── JavaCodeSandboxTemplate.java # 模板方法抽象类
│   │   └── impl/
│   │       ├── JavaCodeSandboxImpl.java     # 原生本地执行实现
│   │       └── JavaDockerCodeSandboxImpl.java # Docker 执行实现
│   └── util/
│       └── ProcessUtil.java                # 进程工具类
├── src/main/resources/
│   ├── application.yml                     # 应用配置文件
│   └── testcode/                           # 测试代码示例
├── tmpCode/                                # 运行时生成的临时代码目录
└── pom.xml                                 # Maven 依赖配置
```

---

## 配置说明

### 修改鉴权密钥

在 [MainController.java](src/main/java/com/chile/chileojcodesandbox/controller/MainController.java) 中修改 `AUTH_REQUEST_SECRET` 常量：

```java
public static final String AUTH_REQUEST_SECRET = "your-secret-key";
```

### 修改 Docker 资源限制

在 [JavaDockerCodeSandboxImpl.java](src/main/java/com/chile/chileojcodesandbox/service/impl/JavaDockerCodeSandboxImpl.java) 的 `initExecutionEnvironment` 方法中调整：

```java
HostConfig hostConfig = HostConfig.newHostConfig()
        .withCpuCount(1L)                        // CPU 核心数
        .withMemory(256 * 1024 * 1024L)          // 内存限制（字节）
        .withMemorySwap(0L)                      // 交换空间
        .withBinds(new Bind(userCodeParentPath, new Volume("/app")))
        .withNetworkMode("none");                // 网络模式
```

### 修改代码黑名单

在 [JavaCodeSandboxTemplate.java](src/main/java/com/chile/chileojcodesandbox/service/template/JavaCodeSandboxTemplate.java) 中修改 `BLACK_LIST`：

```java
public static final List<String> BLACK_LIST = Arrays.asList("File", "exec", "Runtime", "ProcessBuilder");
```

---

## 许可证

[MIT License](LICENSE)
