# KnowPulse（智汇企业知识库）

> 面向中大型组织的企业级知识库管理与 RAG 智能问答平台，基于 **Spring Boot 3 + Spring AI + Vue 3 + Redis Stack + MinIO** 构建。

详细系统架构、数据模型与检索链路说明请查阅 [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)。

---

## 核心能力矩阵

| 能力域 | 核心特性 |
| :--- | :--- |
| **身份认证与组织权限** | JWT 无状态认证 + Redis Token 黑名单（退出/禁用/改密/调权毫秒级下线）、图形验证码防刷、5 次失败锁定 15 分钟、受限管理员邀请码注册、后台员工建档与重置密码、工号（`KP-xxxx`）与部门/职务体系 |
| **三级知识库隔离** | 支持 `PUBLIC`（全员公开）、`DEPARTMENT`（单部门或跨部门协同）、`ADMIN_ONLY`（仅系统管理员）三级数据密级，权限条件在检索前置下推至向量库与数据库 |
| **多格式文档入库与版本覆盖** | 支持 PDF / Word (`.docx`) / Markdown (`.md`) / TXT 上传至 MinIO 对象存储、线程池异步解析、多级章节语义切分、同名文档自动覆盖更新（防新旧版本冲突）、离线 ONNX 中文向量模型（`BAAI/bge-small-zh-v1.5`）写入 Redis Stack HNSW |
| **混合检索与流式问答** | Redis Stack 向量检索 + MySQL `ngram` 全文检索 → RRF 倒数排名融合排序、防幻觉严格拒答 Prompt、DeepSeek OpenAI 兼容协议 SSE 流式响应、多轮上下文、历史会话检索、引用来源一键跳转全文阅读与原文下载 |
| **企业治理与可观测性** | Redis ZSET + Lua 滑动窗口限流（HTTP 429）、热点问答缓存（文档变更自动失效）、ECharts 运营数据看板、Top 10 高频提问/引用文档排行、问答点踩反馈处理闭环（含处理回复回显）、全链路操作审计日志 |

---

## 工程目录结构

```text
knowpulse/
├── README.md                              # 工程说明、架构概览与本地部署指南
├── .gitignore                             # Git 忽略规则（屏蔽 .env、构建产物与本地模型缓存）
├── .env.example                           # 环境变量模板（复制为 .env 后按实际环境配置）
├── deploy/                                # 容器编排与数据库脚本
│   ├── docker-compose.yml                 # MySQL 8 / Redis Stack / MinIO 基础设施编排
│   └── sql/
│       ├── init.sql                       # 10 张核心业务表结构定义
│       ├── migration_user_profile.sql     # 员工工号与职务增量迁移脚本
│       └── migration_feedback_remark.sql  # 问答反馈处理备注增量迁移脚本
├── scripts/                               # Windows PowerShell 研发与运维脚本
│   ├── start-infra.ps1                    # 启动基础设施容器组
│   ├── start-backend.ps1                  # 自动探测 JDK 17+、加载 .env 并启动后端（支持 -Fast）
│   ├── start-frontend.ps1                 # 启动前端 Vite 开发服务
│   └── seed-sample-docs.ps1               # 幂等初始化种子组织架构、知识库与企业制度文档
├── docs/                                  # 架构文档与初始化企业制度语料
│   ├── ARCHITECTURE.md
│   └── sample-docs/                       # 13 篇跨部门标准制度与技术规范文档（.md/.txt/.docx/.pdf）
├── backend/                               # Spring Boot 3.4 + JDK 17 后端服务
└── frontend/                              # Vue 3 + TypeScript + Element Plus + ECharts 前端应用
```

---

## 技术栈

- **后端**：JDK 17、Spring Boot 3.4.5、Spring AI 1.0.0（DeepSeek OpenAI 兼容协议 + 本地 ONNX Embedding `BAAI/bge-small-zh-v1.5`）、MyBatis-Plus 3.5.10.1、JJWT 0.12.6、Apache PDFBox、Apache POI
- **中间件**：MySQL 8.0（含 `ngram` 全文索引）、Redis Stack（HNSW 向量索引 + 滑动窗口限流 + 黑名单与热点缓存）、MinIO（对象存储）
- **前端**：Vue 3、TypeScript、Vite 6、Pinia、Element Plus、ECharts、markdown-it

---

## 本地研发与部署指南

### 1. 环境前置要求
- **Docker Desktop**（运行状态）
- **JDK 17+**（项目内 `backend/.mvn/settings.xml` 已配置国内镜像加速）
- **Maven 3.8+**
- **Node.js 18+**

### 2. 配置环境变量
```powershell
cd knowpulse
Copy-Item .env.example .env
```
按实际环境编辑 `.env`，至少配置有效的 `DEEPSEEK_API_KEY`。
> 若本机存在多版本 JDK，可在 `.env` 中取消注释并设置 `JAVA_HOME=<你的 JDK 17 目录>`。

### 3. 启动服务
打开 3 个终端分别执行：

```powershell
# 1. 启动 MySQL / Redis Stack / MinIO（首次启动自动执行 deploy/sql/init.sql 建表）
.\scripts\start-infra.ps1

# 2. 启动后端服务（默认端口 8080；日常重启可使用 -Fast 跳过编译）
.\scripts\start-backend.ps1

# 3. 启动前端服务（默认端口 5173）
.\scripts\start-frontend.ps1
```

- 前端入口：<http://localhost:5173>
- 后端健康检查：<http://localhost:8080/api/health>
- 接口文档（Swagger）：<http://localhost:8080/swagger-ui.html>

### 4. 数据同步与重解析脚本
如需离线同步 `docs/sample-docs/` 下的最新制度文档或重建全库 Redis 向量索引，可执行：
```powershell
.\scripts\seed-sample-docs.ps1
# 强制同步本地文件至 MinIO、重切分并重建全库 Redis 向量索引：
.\scripts\seed-sample-docs.ps1 -Rebuild -ForceReparse
```

### 5. 局域网联调访问
```powershell
cd frontend
npm run dev -- --host
```
同局域网终端访问 `http://<宿主机IP>:5173` 即可联调，`/api` 请求由 Vite 自动代理至后端 `8080`。

---

## 关键配置与日常操作说明

- **管理员注册与权限变更**：
  - 公开注册默认仅创建普通员工；勾选「我有管理员邀请码」并填写默认邀请码 **`KP-ADMIN-2026`** 可注册系统管理员（可在 `.env` 修改 `ADMIN_INVITE_CODE`，留空即关闭邀请码注册）。
  - 已有系统管理员可在后台「用户管理」直接点击「**新增员工**」建档，或对任意员工执行「**设为管理员 / 降为员工**」（降级时须指定目标归属部门；系统至少保留 1 名启用状态的管理员）。
- **忘记密码与账号管控**：普通员工忘记密码时，由系统管理员在「用户管理 → **重置密码**」处理；密码重置、角色变更或账号禁用后，原登录会话 Token 会立即失效并强制下线。
- **企业文档版本更新**：在「知识库管理」上传与已有文档**同名**的新文件时，系统会自动覆盖旧版本、清理旧向量与热点缓存并重新解析入库，无需先删后传。
- **已有数据库无损升级**：若本地数据库是在旧版本表结构下初始化的，可幂等执行增量迁移脚本补全字段：
  ```powershell
  Get-Content .\deploy\sql\migration_user_profile.sql -Raw | docker exec -i knowpulse-mysql mysql -uroot -pknowpulse_root
  Get-Content .\deploy\sql\migration_feedback_remark.sql -Raw | docker exec -i knowpulse-mysql mysql -uroot -pknowpulse_root
  ```
- **PowerShell 脚本拦截处理**：首次运行 `.ps1` 脚本若提示“禁止运行脚本”，执行一次 `Set-ExecutionPolicy -Scope CurrentUser RemoteSigned` 并确认即可。

---

## 本地初始化种子数据说明（供开发测试联调）

> 以下账号与知识库在首次启动时由 `DataInitializer` 幂等写入，**仅用于本地研发与测试联调；上线生产环境前请修改默认口令并停用测试账号**。

### 预置组织架构与测试账号（共 32 名，涵盖 4 大业务部门 + 系统管理）
下表列出各部门核心角色测试账号（另有 20 名覆盖各业务线员工账号用于分页与权限测试）：

| 工号 | 账号 | 初始密码 | 姓名 | 职务 | 角色 | 所属部门 | 状态 |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| `KP-1001` | `admin` | `admin123` | 系统管理员 | 平台超级管理员 | `ADMIN` | 系统管理 | 启用 |
| `KP-1002` | `employee` | `123456` | 张明 | 行政专员 | `USER` | 行政部 | 启用 |
| `KP-1003` | `adm_zhou` | `adm123456` | 周琳 | 行政主管 | `USER` | 行政部 | 启用 |
| `KP-1004` | `adm_wu` | `adm123456` | 吴磊 | IT资产管理员 | `USER` | 行政部 | 启用 |
| `KP-1005` | `dev_li` | `dev123456` | 李华 | 高级Java开发工程师 | `USER` | 研发部 | 启用 |
| `KP-1006` | `dev_chen` | `dev123456` | 陈涛 | Java架构师 | `USER` | 研发部 | 启用 |
| `KP-1007` | `dev_xu` | `dev123456` | 徐佳 | SRE运维工程师 | `USER` | 研发部 | 启用 |
| `KP-1008` | `hr_wang` | `hr123456` | 王芳 | 资深HRBP | `USER` | 人事部 | 启用 |
| `KP-1009` | `hr_lin` | `hr123456` | 林悦 | 招聘经理 | `USER` | 人事部 | 启用 |
| `KP-1010` | `hr_sun_left` | `hr123456` | 孙强 | 薪酬专员 | `USER` | 人事部 | **禁用**（离职管控验证） |
| `KP-1011` | `fin_zhao` | `fin123456` | 赵敏 | 财务经理 | `USER` | 财务部 | 启用 |
| `KP-1012` | `fin_qian` | `fin123456` | 钱程 | 费用会计 | `USER` | 财务部 | 启用 |

### 预置知识库权限矩阵（6 个知识库 / 13 篇企业制度文档 / 129 个检索段落）

| 知识库名称 | 数据密级 | 授权访问部门 | 文档数量 |
| :--- | :--- | :--- | :--- |
| 员工手册与行政制度 | `PUBLIC` | 全员可见 | 3 篇（`.md` / `.txt`） |
| 后端研发与运维规范 | `PUBLIC` | 全员可见 | 2 篇（`.md`） |
| 研发部核心架构与安全规范 | `DEPARTMENT` | 研发部 | 2 篇（`.md`） |
| 人事制度与薪酬绩效库 | `DEPARTMENT` | 人事部 | 2 篇（`.md` / `.docx`） |
| 财务内控与税务报销库 | `DEPARTMENT` | 财务部、行政部 | 2 篇（`.pdf` / `.docx`） |
| 平台合规与审计运维手册 | `ADMIN_ONLY` | 仅系统管理员 | 2 篇（`.md` / `.txt`） |

---

## 默认服务端口

| 服务 | 宿主机端口 | 用途 |
| :--- | :--- | :--- |
| 前端开发服务 | `5173` | Web 工作台与管理后台 |
| 后端 API 服务 | `8080` | REST API 与 SSE 流式问答接口 |
| MySQL 8.0 | `3307` | 业务数据、切片正文与操作审计日志 |
| Redis Stack | `6380` / `8001` | HNSW 向量索引、热点缓存、限流与黑名单 |
| MinIO | `9000` / `9001` | 原始文档对象存储与管理控制台 |
