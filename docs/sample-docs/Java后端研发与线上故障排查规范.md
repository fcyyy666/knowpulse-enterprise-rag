# 智汇云科技有限公司 · Java 后端研发与线上故障排查规范（V2.0）

> **文档控制信息**
> - 制度编号：`KP-DEV-2026-01` ｜ 版本：`V2.0` ｜ 生效日期：`2026 年 1 月 1 日`
> - 归口部门：研发部架构委员会与 SRE 运维组 ｜ 密级：`L1 全员公开（PUBLIC）`
> - 适用范围：全体后端研发工程师、测试开发工程师、架构师及运维工程师

## 一、 工程分层架构与编码基线

### 1.1 标准分层职责约定
公司基于 Spring Boot 3.x + JDK 17 构建微服务与单体应用，所有 Java 工程必须严格遵循四层清晰边界，禁止跨层越权调用：
1. **Controller 层（接口接入层）**：负责参数格式校验（`@Valid` / `@Validated`）、获取当前登录上下文、调用 Service 编排并返回统一 `Result<T>` 响应体；**禁止在 Controller 中编写复杂业务逻辑或直接注入 Mapper 执行数据库操作**。
2. **Service 层（业务编排层）**：承担核心业务规则校验、状态流转、本地事务控制（`@Transactional`）与领域事件发布；涉及多表写入时须显式指定 `rollbackFor = Exception.class`。
3. **Mapper / Repository 层（数据访问层）**：基于 MyBatis-Plus 封装数据库 CRUD 与复杂 SQL 映射，禁止在 Mapper XML 中拼接未转义的 `${}` 动态参数（防 SQL 注入）。
4. **DTO / VO / Entity 隔离**：数据库实体 `Entity` 严禁直接作为 Controller 入参或出参暴露给前端，必须通过专属 `Request DTO` 与 `VO` 进行字段裁剪与脱敏映射。

### 1.2 统一接口返回体与分段错误码规范
1. 所有对外 REST 接口必须统一返回 `Result<T>` JSON 结构：
   ```json
   {
     "code": 200,
     "message": "操作成功",
     "data": {}
   }
   ```
2. **分段错误码约定**：

| 错误码区间 | 归属模块 | 典型业务场景举例 |
| :--- | :--- | :--- |
| `200` | 请求成功 | 接口正常处理并返回数据 |
| `400 / 401 / 403 / 404 / 409` | 标准 HTTP 语义 | 参数校验失败、未登录/Token失效、无权限、资源不存在、状态冲突 |
| `1001 - 1999` | 用户认证与权限模块 | 用户名密码错误、验证码失效、账号已被禁用、连续失败锁定 |
| `2001 - 2999` | 对象存储与文件模块 | MinIO 上传超时、存储桶写入失败、不支持的文件扩展名或大小超限 |
| `3001 - 3999` | 知识库与文档解析模块 | 知识库名称重复、PDF/DOCX 文本提取异常、切片入库失败 |
| `4001 - 4999` | AI 大模型与 RAG 检索 | 触发单用户问答限流、VectorStore 检索异常、DeepSeek 接口超时或熔断 |

3. **异常处理红线**：禁止在 Controller 或 Service 层使用空 `catch` 块直接吞掉异常；所有可预期的业务校验失败必须抛出 `BusinessException(ErrorCode)`，由 `GlobalExceptionHandler` 统一拦截、记录上下文日志并返回友好提示。

## 二、 日志打印、脱敏与可观测性规范

1. **门面日志强制使用**：全项目统一使用 Lombok `@Slf4j` 打印日志，**严禁在任何生产代码中使用 `System.out.println`、`System.err` 或 `e.printStackTrace()`**。
2. **日志级别语义规范**：
   - `ERROR`：系统不可用、外部中间件连接中断、未捕获运行时异常（须触发告警并附完整异常栈）；
   - `WARN`：可自愈降级场景（如 Redis 限流组件降级放行、缓存未命中回源 DB、外部调用轻微超时重试）；
   - `INFO`：关键业务节点与状态变更（须携带 `traceId`、用户 ID 或文档 ID，如 `docId={}, status={}`）；
   - `DEBUG`：本地调试详情，生产环境默认关闭，禁止高频循环内打印大报文。
3. **敏感信息日志脱敏红线**：严禁在日志中明文打印用户密码、BCrypt 哈希、JWT Token、DeepSeek API Key、银行卡号、完整身份证号或手机号；涉及第三方请求日志时，必须对 `Authorization` 与 `apiKey` 请求头做掩码处理。

## 三、 并发编程、缓存与资源释放避坑清单

1. **线程池创建规范**：禁止使用 `Executors.newFixedThreadPool` 或 `newCachedThreadPool`（默认无界队列或无限线程易引发 OOM）；所有异步任务（如文档解析 `docParseExecutor`）必须显式配置核心线程数、最大线程数、有界队列容量及合理的拒绝策略（如 `CallerRunsPolicy` 或业务告警落库）。
2. **大文件与流资源管理**：文件上传下载、PDFBox/POI 解析等涉及 `InputStream` / `OutputStream` / `PDDocument` 的操作，必须使用 `try-with-resources` 确保异常路径下也能立即关闭句柄，防止文件描述符泄露或堆外内存持续增长。
3. **远程调用隔离**：严禁在 `@Transactional` 数据库事务内部执行 MinIO 文件上传、HTTP 调用大模型或长耗时循环写入，以免长时间占用数据库连接池导致全站雪崩。

## 四、 线上常见故障排查标准流程（SOP）

### 4.1 线上 FullGC 频繁告警排查步骤
当监控平台触发“**FullGC 频率大于 3 次/10 分钟**”或“老年代使用率持续超过 85%”告警时，按以下四步顺序排查：
1. **止血保护**：若业务接口 P99 耗时超过 3s 或出现大面积超时，先在网关或 K8s 控制台将异常实例摘除流量（摘流不杀进程，保留现场），同时按需平滑扩容健康节点。
2. **现场采样观察**：登录受影响容器或宿主机，执行 `jstat -gcutil <pid> 1000 10` 持续观察老年代（`O`）与 FullGC（`FGC`）增长趋势；执行 `jmap -histo:live <pid> | head -n 30` 快速定位内存中存活实例数与占用字节数排名前 30 的对象类型。
3. **转储堆快照分析**：摘流后执行 `jmap -dump:format=b,file=/tmp/heap.hprof <pid>` 导出堆内存快照，下载至本地后使用 **MAT（Eclipse Memory Analyzer Tool）** 分析 Dominator Tree（支配树）与 GC Roots 引用链，定位无法回收的大对象持有者。
4. **高频根因对照检查**：
   - 未设置分页上限的大 SQL 查询一次性将数十万行数据加载到 JVM 内存；
   - 静态 `ConcurrentHashMap` 或本地缓存未配置 `expireAfterWrite` 与 `maximumSize` 上限导致内存持续膨胀；
   - 异步线程池队列积压大量待处理的大文件字节数组（`byte[]`）；
   - 上传解析大文档时未及时关闭底层流或临时缓存未清理。

### 4.2 网关 502 Bad Gateway 与 SSE 流式中断排查清单
1. **排查后端进程存活与 OOM Killer**：执行 `curl -I http://localhost:8080/api/health` 验证应用是否响应，并检查系统日志 `dmesg | grep -i -E "oom|killed"` 确认进程是否因宿主机内存不足被操作系统强杀。
2. **核查 Nginx / 网关反向代理与 SSE 缓冲**：
   - 检查 `proxy_read_timeout` 与 `proxy_send_timeout` 是否过短；
   - 针对 KnowPulse 的 **SSE 流式问答接口（`/api/chat/stream`）**，网关层必须显式关闭响应缓冲（`proxy_buffering off;`、`chunked_transfer_encoding on;`）并将读取超时调大至 **`120s` 以上**，防止网关攒包或误判超时断开长连接。
3. **核查连接池耗尽**：检查 HikariCP 数据库连接池活跃连接数与 Redis Jedis 连接池等待队列，确认是否存在慢 SQL 阻塞或未释放连接的死锁代码。
4. **版本回滚**：比对最近 24 小时内的上线记录与配置中心变更，若确认为新版本引入，立即按发版规范执行 5 分钟快速回滚。

### 4.3 CPU 使用率 100% 飙高排查步骤
1. 使用 `top -Hp <pid>` 找到进程内 CPU 占用最高的线程 ID（十进制 TID），通过 `printf "%x\n" <tid>` 转换为十六进制。
2. 执行 `jstack <pid> | grep -A 30 <hex-tid>` 定位该线程当前堆栈，排查是否存在死循环、正则表达式灾难性回溯（ReDoS）或高频自旋锁竞争。

## 五、 研发常见问题解答（FAQ）

1. **问：我在本地调试时为了方便看 SQL 或返回值，可以临时用 `System.out.println` 吗？**  
   答：提交 Git 代码前必须全部清理。CI 流水线静态扫描及 Code Review 阶段若发现遗留 `System.out.println` 或 `e.printStackTrace()`，将直接打回修改。
2. **问：为什么 SSE 接口在本地 Vite 代理下正常，上了 Nginx 测试环境却一卡一卡的甚至 60 秒断掉？**  
   答：通常是因为 Nginx 默认开启了 `proxy_buffering on` 且 `proxy_read_timeout` 默认只有 60 秒，须在 `/api/chat/stream` 路由块单独配置 `proxy_buffering off;` 并将超时设为 `120s` 以上。

## 六、 附则与修订记录

- **V2.0（2026-01-01）**：补充四层工程职责边界、1001-4999 分段错误码表、CPU 飙高排查及 SSE 网关配置排查 FAQ。
- **V1.8（2025-08-15）**：新增 FullGC 四步排查 SOP 与 502 Bad Gateway 排查清单。
