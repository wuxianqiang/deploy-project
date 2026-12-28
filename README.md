# deploy-project

前端项目自动化部署平台（Spring Boot / MyBatis-Plus / PostgreSQL / MinIO / Docker）。

## v0.1：部署引擎（构建与制品阶段）

```text
POST /api/deployments
        │
        ▼
DeploymentService ── 创建 QUEUED 任务，返回 taskId
        │
        ▼ 有界线程池
DeployExecutor ── CLONE → INSTALL → BUILD → ARTIFACT
        │                         │
        │                   Docker 隔离构建
        ▼
DeploymentReporter ── 状态、步骤、实时日志 → PostgreSQL
                                  ARTIFACT → MinIO ZIP
```

- `DeploymentContext`：纯数据对象，包括项目、环境、工作目录、Git commit、制品信息。
- `DeployStep`：每个步骤只做自身工作，使用 Spring `@Order` 注入顺序。通过 `DeploymentReporter` 输出日志，不依赖任务 Service。
- `GitRunner`：服务端统一 SSH，允许的主机由服务端配置，禁止 HTTP / 本地文件协议。
- `DockerRunner`：独立接口，当前实现用 Docker CLI 参数列表创建 Linux Node 容器，限制 CPU、内存、PID，非 root 用户，超时后清理容器。不把宿主机 Docker socket 或 SSH 密钥挂入构建容器。
- `ArtifactPackager/ArtifactStorage`：校验产物目录，拒绝软链接，ZIP 保存完整站点（含 index.html）到 MinIO。
- PostgreSQL + Flyway 持久化任务与增量日志；任务并发上限、等待队列上限可配置。
- 阶段成功表示构建与制品备份完成，**尚未将站点发布到远程 Nginx/CDN**。后续加入项目配置 CRUD、服务器绑定、CDN 发布、Nginx index 发布/切换、回滚和 WebSocket，单独扩展 Step 和 Reporter。

## 本地启动（Linux 构建服务器）

前置条件：JDK 17+、Maven、Docker Engine / Compose、Git、OpenSSH；运行 Java 的服务端账号能执行 Docker，且已经配置 Git 仓库的 SSH 凭据和可信 known_hosts（不要关闭 SSH 主机校验）。

执行：

```bash
docker compose up -d
cd deploy-server
mvn spring-boot:run
```

依赖 PostgreSQL 和 MinIO 默认启动在本地 5432/9000 端口。可通过环境变量配置数据库、MinIO、工作区、Node 镜像和 Git 主机白名单，参见 [application.yml](deploy-server/src/main/resources/application.yml)。

本地默认账号仅便于开发，生产环境必须更换。不要在构建命令中填写密钥或 token。API 默认只绑定 127.0.0.1、未实现用户鉴权，不可直接暴露公网或开放给不受信任的用户。Docker 权限相当于高权限宿主机访问；正式部署应将 Runner 放到专用隔离机器，控制网络、磁盘、镜像和资源配额。当前是单实例 Runner，重启将未完成的任务标记为失败，不自动重复执行。构建路径需在 Docker daemon 所在的同一台 Linux 主机。

健康检查：`curl http://127.0.0.1:8080/actuator/health`（旧 `/api/health` 暂保留兼容）。

### 发起任务

将仓库、分支、构建命令、产物目录替换为实际项目配置（产物目录须包含 index.html，构建命令必须能正常退出；npm dev/start 这类常驻服务不适合制品构建）：

```bash
curl -X POST http://127.0.0.1:8080/api/deployments \
  -H 'Content-Type: application/json' \
  -d '{
    "projectKey":"demo-web",
    "environment":"test",
    "repository":"git@github.com:YOUR_ORG/YOUR_REPO.git",
    "branch":"main",
    "installCommand":"npm ci",
    "buildCommand":"npm run build",
    "outputDirectory":"dist"
  }'
```

响应 HTTP 202、Location 和 `{"taskId":"..."}`。任务状态为 QUEUED、RUNNING、SUCCESS 或 FAILED。如果队列已满，任务仍有 ID，状态立即为 FAILED；前端可用 ID 查询原因。

```bash
curl http://127.0.0.1:8080/api/deployments/TASK_ID
curl 'http://127.0.0.1:8080/api/deployments/TASK_ID/logs?after=0&limit=100'
curl 'http://127.0.0.1:8080/api/deployments?projectKey=demo-web&environment=test'
```

日志使用自增 ID 游标：下一次轮询的 after 传上一批最后一条日志 ID。任务成功后 artifactKey 指向 bucket `deploy-artifacts` 中的 `projects/{projectKey}/{environment}/{taskId}/artifact.zip`。每次任务使用独立工作目录，结束后清理。

### 测试

```bash
cd deploy-server
mvn verify
```

API 测试使用 H2 (PostgreSQL 兼容模式) 及模拟的 Git、Docker、对象存储，实际验证 Spring HTTP 接口、Flyway、MyBatis-Plus、异步流程与 ZIP 内容；另有命令运行、超时、Docker 参数与清理、目录安全测试。真实 SSH、Docker daemon、PostgreSQL 和 MinIO 的联合部署需要在符合前置条件的 Linux 构建服务器上运行上述示例。
