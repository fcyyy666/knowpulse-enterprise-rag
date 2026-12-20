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
│   └── sql\
│       ├── init.sql          # 10 张核心表与初始表结构
│       └── migration_user_profile.sql  # 企业员工工号与职务增量迁移脚本
├── scripts\                  # 一键启动与数据导入脚本（Windows PowerShell）
│   ├── start-infra.ps1       # 启动 Docker 中间件
│   ├── start-backend.ps1     # 自动切 JDK 17、加载 .env 并启动后端
│   ├── start-frontend.ps1    # 启动前端开发服务器
│   └── seed-sample-docs.ps1  # 一键幂等导入多格式示例文档并向量化
├── docs\                     # 架构文档与后续示例文档
│   ├── ARCHITECTURE.md
│   └── sample-docs\
├── backend\                  # Spring Boot 3 + Spring AI + MyBatis-Plus 后端
└── frontend\                 # Vue 3 + TypeScript + Element Plus 前端
```

## 已完成核心模块

- **Phase 1 · 基础架构与权限体系**：Docker Compose 一键编排 MySQL 8 / Redis Stack / MinIO，JWT 认证 + 双角色 RBAC（`ADMIN` / `USER`），现代浅色 SaaS 前端框架。
- **Phase 2 · 文档异步解析与本地向量化**：支持 PDF / Word (`.docx`) / Markdown (`.md`) / TXT 上传至 MinIO，Spring 线程池异步解析（含 PDF 视觉断行还原与 DOCX 标准 Markdown 表格输出）、多级章节聚合与防孤立标题切片、离线 ONNX 向量模型（`BAAI/bge-small-zh-v1.5`）入库 Redis Stack HNSW，提供在线全文直读与切片可视化预览。
- **Phase 3 · 混合检索与 DeepSeek 流式问答**：Redis Stack 向量检索 + MySQL `ngram` 全文检索与精确词匹配 → RRF 倒数排名融合，防幻觉 Prompt，DeepSeek OpenAI 兼容协议 SSE 流式输出，多轮会话上下文、可折叠引用来源与原文下载、点赞/点踩反馈。
- **Phase 4 · 企业级治理与数据监控看板**：Redis ZSET + Lua 滑动窗口限流（HTTP 429），热点问答 Redis 缓存（`0 Token` 秒级命中，文档变更自动失效），管理员 ECharts 监控看板（调用/缓存趋势、知识库切片分布、Token 消耗与耗时）及问答反馈审核闭环。
- **Phase 5 · 企业级安全、权限隔离与员工体验闭环**：图形验证码防刷 + 5 次失败锁号 15 分钟 + JWT 黑名单登出/禁用失效 + 审计日志；企业员工工号（`KP-1001` 递增）与独立职务体系；登录页按部门分组「演示快捷填充」下拉菜单；管理员邀请码注册（默认 `KP-ADMIN-2026`）与后台角色提权/降级（支持指定归属部门）；4 大核心部门（`研发部` / `行政部` / `人事部` / `财务部`）与知识库三级可见性隔离；员工端文档中心（支持文控头与表格排版阅读）、个人中心、部门感知动态推荐提问、用户管理页成员概览与企业邮箱一键复制、32 名企业员工组织名录，以及点赞自动归档/点踩待处理闭环与 Top 10 榜单。

## 端口与默认账号

| 服务 | 宿主机端口 | 说明 | 默认账号 / 密码 |
| :--- | :--- | :--- | :--- |
| 前端开发服务器 | `5173` | <http://localhost:5173> | 见下方系统演示账号 |
| 后端 API | `8080` | Swagger: `/swagger-ui.html` | - |
| MySQL 8 | `3307` | 避开本机 `3306` | `root` / `knowpulse_root` |
| Redis Stack | `6380` / `8001` | Redis / RedisInsight UI | 密码 `knowpulse_redis` |
| MinIO | `9000` / `9001` | S3 API / Web 控制台 | `knowpulse` / `knowpulse_minio` |

**系统演示账号（共 32 名预置员工，按软件科技企业「智汇云科技有限公司」建模，后端启动自动幂等初始化；下表列出 12 名核心体验账号，另预置 20 名覆盖各部门的三字姓名员工构成 4 页完整企业名录）：**

| 工号 | 账号 | 密码 | 姓名 | 职务 | 角色 | 所属部门 | 状态 | 可见知识库范围 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| `KP-1001` | `admin` | `admin123` | 系统管理员 | 平台超级管理员 | 系统管理员 | `系统管理` | 启用 | 全部 6 个知识库（含机密/合规库与管理后台） |
| `KP-1002` | `employee` | `123456` | 张明 | 行政专员 | 普通员工 | `行政部` | 启用 | 2 个全员库 + `财务内控与税务报销库`（跨部门共享） |
| `KP-1003` | `adm_zhou` | `adm123456` | 周琳 | 行政主管 | 普通员工 | `行政部` | 启用 | 同行政部 |
| `KP-1004` | `adm_wu` | `adm123456` | 吴磊 | IT资产管理员 | 普通员工 | `行政部` | 启用 | 同行政部 |
| `KP-1005` | `dev_li` | `dev123456` | 李华 | 高级Java开发工程师 | 普通员工 | `研发部` | 启用 | 2 个全员库 + `研发部核心架构与安全规范` |
| `KP-1006` | `dev_chen` | `dev123456` | 陈涛 | Java架构师 | 普通员工 | `研发部` | 启用 | 同研发部 |
| `KP-1007` | `dev_xu` | `dev123456` | 徐佳 | SRE运维工程师 | 普通员工 | `研发部` | 启用 | 同研发部 |
| `KP-1008` | `hr_wang` | `hr123456` | 王芳 | 资深HRBP | 普通员工 | `人事部` | 启用 | 2 个全员库 + `人事制度与薪酬绩效库` |
| `KP-1009` | `hr_lin` | `hr123456` | 林悦 | 招聘经理 | 普通员工 | `人事部` | 启用 | 同人事部 |
| `KP-1010` | `hr_sun_left` | `hr123456` | 孙强 | 薪酬专员 | 普通员工 | `人事部` | **禁用** | 演示已离职员工拦截登录与状态管控 |
| `KP-1011` | `fin_zhao` | `fin123456` | 赵敏 | 财务经理 | 普通员工 | `财务部` | 启用 | 2 个全员库 + `财务内控与税务报销库` |
| `KP-1012` | `fin_qian` | `fin123456` | 钱程 | 费用会计 | 普通员工 | `财务部` | 启用 | 同财务部 |

**预置企业知识库权限矩阵（共 6 个知识库，13 篇 `.md`/`.txt`/`.docx`/`.pdf` 完整企业制度与 SOP 文档，累计 129 个知识段落、约 4.5 万字）：**

| 知识库名称 | 可见范围 | 授权部门 | 示例文档数 |
| :--- | :--- | :--- | :--- |
| `员工手册与行政制度` | 全员可见 (`PUBLIC`) | 全员 | 3 篇（`.md` / `.txt`） |
| `后端研发与运维规范` | 全员可见 (`PUBLIC`) | 全员 | 2 篇（`.md`） |
| `研发部核心架构与安全规范` | 指定部门 (`DEPARTMENT`) | `研发部` | 2 篇（`.md`） |
| `人事制度与薪酬绩效库` | 指定部门 (`DEPARTMENT`) | `人事部` | 2 篇（`.md` / `.docx`） |
| `财务内控与税务报销库` | 跨部门共享 (`DEPARTMENT`) | `财务部, 行政部` | 2 篇（`.pdf` / `.docx`） |
| `平台合规与审计运维手册` | 仅管理员 (`ADMIN_ONLY`) | 仅管理员 | 2 篇（`.md` / `.txt`） |

> **管理员授权机制说明**：登录页支持「演示快捷填充」按部门切换体验账号；公开注册默认仅限普通员工，如需注册管理员账号须填写 `.env` 中配置的管理员邀请码（默认 `KP-ADMIN-2026`），或由现有管理员在后台「用户管理」中对员工执行「设为管理员 / 降为员工」权限变更。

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
2. **启动后端**：运行 `.\scripts\start-backend.ps1`（首次启动会自动初始化 32 个演示账号、6 个企业知识库并异步导入解析全部 13 篇多格式示例文档）。
3. **启动前端**：运行 `.\scripts\start-frontend.ps1`（首次运行自动 `npm install`），访问 <http://localhost:5173>。

> 如需单独补齐导入或全量重解析 `docs/sample-docs/` 下的全部示例文档（含 `.md` / `.txt` / `.docx` / `.pdf`），可随时运行一键导入脚本：
> ```powershell
> .\scripts\seed-sample-docs.ps1
> # 如需对全库已有文档强制重新切片并重建 Redis 向量索引：
> .\scripts\seed-sample-docs.ps1 -Rebuild -ForceReparse
> ```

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
