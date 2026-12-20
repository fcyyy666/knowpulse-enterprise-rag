# Java 后端研发与线上故障排查规范（V1.8）

## 一、统一接口返回体与错误码规范

1. 所有 REST 接口必须统一返回 `Result<T>` JSON 结构：
   ```json
   {
     "code": 200,
     "message": "操作成功",
     "data": {}
   }
   ```
2. 分段错误码约定：
   - `200`：请求成功；
   - `400 / 401 / 403 / 404 / 409`：标准 HTTP 语义错误；
   - `1001 - 1999`：用户认证与权限模块错误（如用户名密码错误、账号禁用）；
   - `2001 - 2999`：文件存储与 MinIO 对象存储异常；
   - `3001 - 3999`：知识库、文档解析与向量化模块错误；
   - `4001 - 4999`：AI 大模型调用、限流与 RAG 检索异常。
3. 禁止在 Controller 层直接吞掉异常，所有业务异常必须抛出 `BusinessException`，由 `GlobalExceptionHandler` 统一拦截并返回友好提示。

## 二、日志打印规范

1. 必须使用 `@Slf4j` 门面日志，禁止在生产代码中使用 `System.out.println` 或 `e.printStackTrace()`。
2. 关键链路日志应包含 `traceId`、用户 ID 或文档 ID（如 `docId={}`），便于线上按关键字快速串联问题。
3. 严禁在日志中明文打印密码、JWT Token、DeepSeek API Key、手机号或身份证号等敏感信息。

## 三、线上 FullGC 频繁告警排查步骤

当监控平台触发“**FullGC 频率大于 3 次/10 分钟**”或“老年代使用率持续超过 85%”告警时，按以下顺序排查：

1. **止血保护**：若业务响应超时（P99 > 3s），先在网关或 K8s 将问题节点摘除流量或平滑扩容实例。
2. **现场保留**：执行 `jstat -gcutil <pid> 1000 10` 观察老年代（O）与 FullGC（FGC）变化趋势；使用 `jmap -histo:live <pid> | head -n 30` 快速定位存活对象 Top 列表。
3. **转储堆快照**：必要时执行 `jmap -dump:format=b,file=/tmp/heap.hprof <pid>`，下载后使用 **MAT（Memory Analyzer Tool）** 分析 Dominator Tree 与大对象引用链。
4. **常见根因检查**：
   - 未分页的大 SQL 查询一次性把几十万条记录加载到 JVM 内存；
   - 静态 `Map` / 本地缓存未设置过期时间与容量上限（导致内存泄漏）；
   - 异步线程池使用无界队列 `LinkedBlockingQueue` 堆积大量任务；
   - 大文件上传解析未及时释放 `InputStream` 或字节数组。

## 四、网关 502 Bad Gateway 故障排查清单

1. 检查后端服务进程是否存活（`curl -I http://localhost:8080/api/health`）以及是否发生 OOM Killer 强杀（`dmesg | grep -i oom`）。
2. 检查 Nginx / 网关配置的 `proxy_read_timeout` 是否过短；对于 **SSE 流式问答接口**，必须关闭缓冲（`proxy_buffering off;`）并将超时时间调大至 `120s` 以上。
3. 检查数据库连接池（HikariCP）与 Redis 连接池（Jedis）是否耗尽，是否存在慢 SQL 阻塞 Tomcat 工作线程。
4. 查看最近一次发版记录与配置变更，必要时执行一键回滚恢复服务。
