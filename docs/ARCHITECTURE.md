# KnowPulse（智汇企业知识库）架构与需求设计文档

## 1. 项目定位与角色

- **毕业设计题目**：基于 Spring Boot 与 RAG 技术的企业知识库智能问答系统设计与实现
- **业务背景**：通用企业内部知识库（模拟科技公司：员工手册、报销/请假制度、Java 开发规范、线上故障排查手册）
- **用户角色**：
  - `USER`（普通员工）：知识库问答、历史会话管理、引用来源查看与原文下载、点赞/点踩反馈
  - `ADMIN`（管理员）：知识库与文档管理、切片可视化预览、用户管理、反馈处理、数据与成本监控看板

## 2. 技术栈全景

| 层级 | 技术选型 | 说明 |
| :--- | :--- | :--- |
| 后端框架 | JDK 17 + Spring Boot 3.4.5 + Spring AI 1.0.0 BOM + MyBatis-Plus 3.5.10.1 | 企业主流技术栈 |
| 鉴权安全 | JWT（JJWT 0.12.6）+ BCrypt + `@RequireAdmin` RBAC 拦截器 | 无状态鉴权，避免 Spring Security 默认表单拦截 |
| 对象存储 | MinIO（抽象 `FileStorageService` 策略接口） | 可扩展切换阿里云 OSS / 本地存储 |
| 数据库 | MySQL 8.0（业务表 + `ngram` 全文索引） | 宿主机端口 `3307`（避开本机 `3306`） |
| 缓存与向量库 | Redis Stack（缓存 / 滑动窗口限流 / 向量检索） | 宿主机端口 `6380` / UI `8001`（避开本机 `6379`） |
| AI 与 RAG | DeepSeek 官方 API（`deepseek-chat`，SSE 流式）+ 本地 ONNX `BAAI/bge-small-zh-v1.5` | 单 Key 零额外向量化成本，兼顾数据隐私 |
| 前端框架 | Vue 3 + TypeScript + Vite 6 + Pinia + Element Plus + ECharts | 现代极简 SaaS 浅色风 |

## 3. 目录分类规范

```text
E:\MyProject\knowpulse\
├── README.md                 # 项目说明与快速启动
├── .gitignore                # Git 忽略规则
├── .env.example              # 环境变量模板
├── deploy\                   # 容器编排与 SQL 初始化
│   ├── docker-compose.yml
│   └── sql\init.sql
├── scripts\                  # Windows PowerShell 一键启动脚本
│   ├── start-infra.ps1
│   ├── start-backend.ps1
│   └── start-frontend.ps1
├── docs\                     # 项目架构文档与示例演示文档
│   ├── ARCHITECTURE.md
│   └── sample-docs\
├── backend\                  # Spring Boot 3 后端工程
└── frontend\                 # Vue 3 + TypeScript 前端工程
```

## 4. 数据库核心表（共 8 张）

1. `sys_user`：用户账号、BCrypt 哈希、角色（`USER`/`ADMIN`）与状态
2. `kb_base`：知识库分类及文档/切片计数
3. `kb_document`：文档元信息、MinIO 桶与对象键、异步解析状态（`PENDING`/`PROCESSING`/`COMPLETED`/`FAILED`）
4. `kb_doc_chunk`：文档切片内容（带 `ngram` 全文索引，支撑切片预览、关键词检索与引用溯源）
5. `chat_session`：多轮对话会话（可绑定单个知识库或全局检索）
6. `chat_message`：消息内容、引用来源 JSON、Token 消耗、耗时与缓存命中标记
7. `chat_feedback`：用户对 AI 回答的点赞/点踩反馈及处理状态
8. `api_usage_log`：大模型调用监控、缓存命中率与成本统计日志

## 5. RAG 混合检索与问答流程（Phase 2~3 目标）

1. **离线入库管道**：上传 PDF/Word/MD/TXT → 存 MinIO → 线程池异步解析与滑窗切片 → 写 `kb_doc_chunk` → 本地 ONNX 向量化写 Redis Stack。
2. **在线问答管道**：Redis 滑动窗口限流 → 热点问答缓存校验 → 向量语义检索 + MySQL 全文关键词检索 → RRF 融合排序 → 组装防幻觉 Prompt → 调用 DeepSeek 官方 API SSE 流式输出 → 返回引用来源并记录 Token 与耗时。

## 6. 分阶段开发路线图

- **阶段 1（已完成）**：目录规范、Docker Compose、8 张表 SQL、后端骨架 + JWT/RBAC + MinIO 策略抽象、Vue 3 极简 SaaS 前端壳与用户管理联调
- **阶段 2**：知识库 CRUD、MinIO 文档上传下载、PDF/Word/MD/TXT 线程池异步解析与滑窗切片、本地 ONNX 向量化入 Redis Stack、前端切片可视化预览
- **阶段 3**：混合检索（向量 + 关键词 RRF 融合）、DeepSeek SSE 流式问答、引用来源卡片、多轮会话、点赞/点踩反馈
- **阶段 4**：Redis 滑动窗口限流、热点问答缓存、ECharts 数据与成本监控看板、企业模拟演示文档
