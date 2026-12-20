# KnowPulse（智汇企业知识库）

> **基于 Spring Boot 与 RAG 技术的企业知识库智能问答系统设计与实现**

项目根目录：`E:\MyProject\knowpulse`  
详细架构与数据库说明请查阅 [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)。

---

## 目录结构

```text
E:\MyProject\knowpulse\
├── README.md                 # 项目说明与启动指南
├── .gitignore                # Git 忽略规则
├── .env.example              # 环境变量模板（复制为 .env 后填入 DeepSeek API Key）
├── deploy\                   # 容器编排与数据库初始化
│   ├── docker-compose.yml    # 一键编排 MySQL 8 / Redis Stack / MinIO
│   └── sql\init.sql          # 10 张核心表与初始演示数据
├── scripts\                  # 一键启动脚本（Windows PowerShell）
│   ├── start-infra.ps1       # 启动 Docker 中间件
│   ├── start-backend.ps1     # 自动切 JDK 17、加载 .env 并启动后端
│   └── start-frontend.ps1    # 启动前端开发服务器
├── docs\                     # 架构文档与后续示例文档
│   ├── ARCHITECTURE.md
│   └── sample-docs\
├── backend\                  # Spring Boot 3 + Spring AI + MyBatis-Plus 后端
└── frontend\                 # Vue 3 + TypeScript + Element Plus 前端
```

## 已完成核心模块

- **Phase 1 · 基础架构与权限体系**：Docker Compose 一键编排 MySQL 8 / Redis Stack / MinIO，JWT 认证 + 双角色 RBAC（`ADMIN` / `USER`），现代浅色 SaaS 前端框架。
- **Phase 2 · 文档异步解析与本地向量化**：支持 PDF / Word (`.docx`) / Markdown (`.md`) / TXT 上传至 MinIO，Spring 线程池异步解析、标题感知滑动窗口切片、离线 ONNX 向量模型（`BAAI/bge-small-zh-v1.5`）入库 Redis Stack HNSW，提供切片可视化预览。
- **Phase 3 · 混合检索与 DeepSeek 流式问答**：Redis Stack 向量检索 + MySQL `ngram` 全文检索与精确词匹配 → RRF 倒数排名融合，防幻觉 Prompt，DeepSeek OpenAI 兼容协议 SSE 流式输出，多轮会话上下文、可折叠引用来源与原文下载、点赞/点踩反馈。
- **Phase 4 · 企业级治理与数据监控看板**：Redis ZSET + Lua 滑动窗口限流（HTTP 429），热点问答 Redis 缓存（`0 Token` 秒级命中，文档变更自动失效），管理员 ECharts 监控看板（调用/缓存趋势、知识库切片分布、Token 消耗与耗时）及问答反馈审核闭环。
- **Phase 5 · 企业级安全、权限隔离与员工体验闭环**：图形验证码防刷 + 5 次失败锁号 15 分钟 + JWT 黑名单登出/禁用失效 + 审计日志；4 大核心部门（`研发部` / `行政部` / `人事部` / `财务部`）与知识库三级可见性隔离（全员公开 / 指定部门 / 仅管理员），检索与缓存均按权限范围隔离；员工端文档中心（在线阅读与关键字高亮）、个人中心（资料/改密/收藏/反馈进度）、部门感知动态推荐提问，以及看板高频提问与热门引用文档 Top 10 榜单。

## 端口与默认账号

| 服务 | 宿主机端口 | 说明 | 默认账号 / 密码 |
| :--- | :--- | :--- | :--- |
| 前端开发服务器 | `5173` | <http://localhost:5173> | 见下方系统演示账号 |
| 后端 API | `8080` | Swagger: `/swagger-ui.html` | - |
| MySQL 8 | `3307` | 避开本机 `3306` | `root` / `knowpulse_root` |
| Redis Stack | `6380` / `8001` | Redis / RedisInsight UI | 密码 `knowpulse_redis` |
| MinIO | `9000` / `9001` | S3 API / Web 控制台 | `knowpulse` / `knowpulse_minio` |

**系统演示账号（后端启动时自动初始化）：**

| 账号 | 密码 | 角色 | 所属部门 | 可见知识库范围 |
| :--- | :--- | :--- | :--- | :--- |
| `admin` | `admin123` | 系统管理员 | `系统管理` | 全部知识库（含机密库与管理后台） |
| `employee` | `123456` | 普通员工 | `行政部` | 全员公开知识库 |
| `dev_li` | `dev123456` | 普通员工 | `研发部` | 全员公开 + `研发部核心架构与安全规范` |
| `hr_wang` | `hr123456` | 普通员工 | `人事部` | 全员公开知识库 |

---

## 快速启动指南（推荐一键脚本）

> 使用前请先打开 **Docker Desktop**。首次运行请先在根目录将 `.env.example` 复制为 `.env` 并填入 `DEEPSEEK_API_KEY`。

打开 3 个 PowerShell 窗口，分别执行：

```powershell
# 窗口 1：启动 MySQL 8 + Redis Stack + MinIO（若已在 Docker Desktop 启动 deploy 容器组可跳过此步）
cd E:\MyProject\knowpulse
.\scripts\start-infra.ps1

# 窗口 2：启动后端（自动探测系统 JDK 17+ 与 .env；日常演示可用 -Fast 直接启动 JAR 跳过 Maven 编译）
cd E:\MyProject\knowpulse
.\scripts\start-backend.ps1
# 快速模式（可选）：.\scripts\start-backend.ps1 -Fast

# 窗口 3：启动前端（首次运行自动执行 npm install）
cd E:\MyProject\knowpulse
.\scripts\start-frontend.ps1
```

启动完成后访问：<http://localhost:5173>  
后端健康检查：<http://localhost:8080/api/health>

---

## 其他电脑从零本地运行指南

如果要将项目代码发给老师、同学或在其他 Windows 电脑本地运行，只需按以下 4 步操作：

### 1. 前置环境准备
- **Docker Desktop**（启动并保持运行）
- **JDK 17+**（`java -version` 检查）
- **Maven 3.8+**（`mvn -v` 检查，项目内 [backend/.mvn/settings.xml](backend/.mvn/settings.xml) 已内置阿里云镜像）
- **Node.js 18+**（`node -v` 检查）

### 2. 配置环境变量
```powershell
cd <项目根目录>\knowpulse
Copy-Item .env.example .env
```
编辑 `.env`，填入有效的 `DEEPSEEK_API_KEY`。  
> 若对方电脑默认安装了多个 JDK（例如系统默认 JDK 8），可在 `.env` 末尾取消注释并设置 `JAVA_HOME=你的JDK17路径`。

### 3. 一键启动服务
1. **启动中间件**：运行 `.\scripts\start-infra.ps1`（首次启动会自动执行 [deploy/sql/init.sql](deploy/sql/init.sql) 建好全部 10 张表）。
2. **启动后端**：运行 `.\scripts\start-backend.ps1`（首次启动会自动初始化 4 个演示账号与 3 个知识库）。
3. **启动前端**：运行 `.\scripts\start-frontend.ps1`（首次运行自动 `npm install`），访问 <http://localhost:5173>。

> 示例测试文档已内置在 `docs/sample-docs/` 目录，管理员登录后可在「知识库管理」中直接上传体验。

### 4. 同局域网共享演示（对方免装环境）
若只需让同局域网电脑直接访问你本机跑好的项目，前端启动时加上 `--host`：
```powershell
cd <项目根目录>\knowpulse\frontend
npm run dev -- --host
```
同局域网设备打开 `http://<你的局域网IP>:5173` 即可使用（`/api` 请求会自动代理到本机后端 `8080`）。

### 常见问题排错
- **PowerShell 提示“在此系统上禁止运行脚本”**：执行一次 `Set-ExecutionPolicy -Scope CurrentUser RemoteSigned` 后输入 `Y` 确认即可。
- **端口冲突**：本机需确保 `5173`（前端）、`8080`（后端）、`3307`（MySQL）、`6380`/`8001`（Redis Stack）、`9000`/`9001`（MinIO）未被其他程序占用。

### 手动命令启动（可选）

```powershell
# 1. 中间件
docker compose -f deploy/docker-compose.yml up -d

# 2. 后端
cd backend
mvn -s .mvn/settings.xml spring-boot:run

# 3. 前端
cd frontend
npm run dev
```
