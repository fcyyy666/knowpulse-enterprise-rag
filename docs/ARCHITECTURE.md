# KnowPulse（智汇企业知识库）系统架构设计文档

## 1. 系统定位与角色体系

KnowPulse 是面向中大型企业研发、行政、人事与财务协同场景的企业级知识库管理与 RAG 智能问答平台，核心解决内部制度分散、检索效率低、大模型幻觉及跨部门数据越权泄露问题。系统采用 `USER`（普通员工）与 `ADMIN`（系统管理员）双角色 RBAC 模型：默认内置初始系统管理员 `admin`（职务：平台超级管理员），支持通过后台「用户管理」新增或提权员工，或凭受限管理员邀请码（`ADMIN_INVITE_CODE`）注册扩展管理员；同时内置权限防线——禁止管理员禁用或降级自身账号、系统至少保留 1 名启用状态的管理员、角色变更与重置密码均实时吊销旧 Token。

- **普通员工（`USER`）**：
  - **企业文档中心**：按所属部门权限浏览授权知识库，支持跨全库文件名检索、Markdown/Word/PDF/TXT 在线全文阅读（含文控头与表格排版）、关键词高亮与原文件下载。
  - **智能问答工作台**：支持多轮对话、历史会话关键词搜索、按知识库或全局范围提问、引用来源折叠预览、一键跳转文档中心在线阅读原文、问答收藏与点赞/点踩反馈。
  - **个人中心**：自助维护个人头像、姓名与企业邮箱，修改登录密码（自动吊销旧会话），查看收藏夹与个人反馈处理进度及管理员回复。
- **系统管理员（`ADMIN`）**：
  - **知识库与文档管理**：知识库 CRUD 与三级可见性配置、多格式文档批量上传（同名文档自动覆盖旧版本并清理旧向量，防止版本冲突）、在线重解析与段落级切片可视化预览。
  - **组织与账号治理**：员工分页检索、后台新增员工建档（自动递增分配 `KP-xxxx` 工号）、部门/职务维护、账号启停、角色提权/降权（同步吊销旧 Token）、员工密码重置。
  - **运营看板与安全审计**：ECharts 调用/缓存/Token 趋势图、知识库占比饼图、Top 10 热门提问与高频引用文档排行、点踩反馈审核闭环（支持填写处理回复）、10 模块全链路操作审计日志。

---

## 2. 技术栈全景

| 层级 | 技术选型 | 架构说明 |
| :--- | :--- | :--- |
| 后端框架 | JDK 17 + Spring Boot 3.4.5 + Spring AI 1.0.0 + MyBatis-Plus 3.5.10.1 | 核心业务逻辑、线程池异步解析、事务控制 |
| 认证与安全 | JJWT 0.12.6 + BCrypt + `@RequireAdmin` + Redis Token 黑名单 | 无状态认证、图形验证码防刷、5 次失败锁号、实时吊销会话 |
| 对象存储 | MinIO（抽象 `FileStorageService` 策略接口） | 原始文档持久化存储，支持平滑扩展至云 OSS |
| 关系数据库 | MySQL 8.0（宿主机端口 `3307`，含 `ngram` 全文索引） | 业务实体、切片正文、问答记录与审计日志 |
| 缓存与向量库 | Redis Stack（宿主机端口 `6380` / UI `8001`） | HNSW 向量检索、Lua 滑动窗口限流、热点问答缓存、Token 黑名单 |
| AI 与向量模型 | DeepSeek API（`deepseek-chat` SSE 流式）+ 本地 ONNX `BAAI/bge-small-zh-v1.5` | 本地零成本向量化兼顾内网数据隐私，外部模型负责流式推理 |
| 前端工程 | Vue 3 + TypeScript + Vite 6 + Pinia + Element Plus + ECharts | 现代企业级浅色 SaaS 响应式工作台 |

---

## 3. 核心业务链路

### 3.1 离线文档入库与版本覆盖管道
1. 管理员上传 `.pdf` / `.docx` / `.md` / `.txt` 文档至指定知识库；
2. 后端检查同知识库下是否存在同名文档：若存在则覆盖更新记录并清理 MinIO 旧对象，确保不产生新旧版本并存污染检索；
3. 文档状态置为 `PENDING`，清空对应知识库热点缓存，由 `docParseExecutor` 线程池异步执行解析：
   - **PDF**：Apache PDFBox 提取并修复视觉硬换行；
   - **DOCX**：Apache POI 提取段落并将表格转为标准 Markdown 表格；
   - **章节语义切分**：`TextChunker` 按多级标题聚合切分，消除孤立短标题碎片；
4. 切片写入 MySQL `kb_doc_chunk`（带 `ngram` 全文索引），并通过本地 ONNX 模型批量向量化写入 Redis Stack `knowpulse-idx`，更新文档状态为 `COMPLETED`。

### 3.2 在线混合检索与防幻觉问答管道
1. **治理前置**：Redis ZSET + Lua 脚本校验单用户 60 秒窗口限流（默认 15 次/分钟）；
2. **权限前置**：`KbPermissionService` 根据用户角色与 `department` 计算 `authorizedKbIds`；
3. **热点缓存**：基于 `(effectiveKbId, permScope, normalizedQuestion)` 查询 Redis 热点缓存，命中则 0 Token 秒级返回；
4. **双路召回 + RRF 融合**：权限下推至 Redis Stack 向量检索（KNN）与 MySQL `ngram` 全文关键词检索，经 RRF（Reciprocal Rank Fusion）融合排序；
5. **防幻觉生成与落库**：相似度低于阈值或无命中时强制拒答；命中则组装严格引用约束 Prompt 调用 DeepSeek SSE 流式输出，返回带 `docId` 与 `chunkIndex` 的引用来源卡片并记录 `api_usage_log`。

---

## 4. 数据库核心表（共 10 张）

| 表名 | 用途说明 |
| :--- | :--- |
| `sys_user` | 用户账号、工号（`employee_no`）、姓名、职务（`job_title`）、邮箱、BCrypt 哈希、角色（`USER`/`ADMIN`）、部门（`department`）与状态 |
| `kb_base` | 知识库分类、可见范围（`PUBLIC`/`DEPARTMENT`/`ADMIN_ONLY`）、授权部门列表（`allowed_departments`）及文档/切片统计 |
| `kb_document` | 文档元信息、MinIO 桶与对象键、异步解析状态（`PENDING`/`PROCESSING`/`COMPLETED`/`FAILED`） |
| `kb_doc_chunk` | 文档切片正文（带 `ngram` 全文索引）与 Redis 向量标识 |
| `chat_session` | 多轮对话会话及绑定检索范围 |
| `chat_message` | 对话消息正文、引用来源 JSON、Token 消耗、耗时与缓存命中标记 |
| `chat_feedback` | 问答评价（点赞自动归档 / 点踩待处理）、处理状态与管理员处理备注（`handle_remark`） |
| `api_usage_log` | 大模型调用耗时、Token 成本、缓存命中率与异常监控日志 |
| `chat_favorite` | 员工个人问答收藏夹 |
| `sys_audit_log` | 认证、人员治理、知识库变更、反馈闭环全链路操作审计日志 |

---

## 5. 目录分类规范

```text
knowpulse/
├── README.md
├── .gitignore
├── .env.example
├── deploy/
│   ├── docker-compose.yml
│   └── sql/
│       ├── init.sql
│       ├── migration_user_profile.sql
│       └── migration_feedback_remark.sql
├── scripts/
│   ├── start-infra.ps1
│   ├── start-backend.ps1
│   ├── start-frontend.ps1
│   └── seed-sample-docs.ps1
├── docs/
│   ├── ARCHITECTURE.md
│   └── sample-docs/
├── backend/
└── frontend/
```
