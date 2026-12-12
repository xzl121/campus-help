# CampusHelp 校园工单系统

基于 Spring Boot + MyBatis + MySQL 的校园报修工单系统。它不是 CRUD 样品，重点在把几个
容易写错的工程问题做对，并留下可复现的证据：状态机、并发接单、事务边界、N+1 查询、索引设计。

## 功能

| 角色 | 能力 |
| --- | --- |
| 学生 | 提交工单、查看本人分页列表、查看本人工单详情与操作时间线 |
| 工作人员 | 查看待接单分页列表、接单、开始处理、关闭、查看本人处理中的分页列表 |
| 所有人 | 登录、查询当前身份、退出 |

每张工单带一条完整操作时间线：谁在什么时候接了单、开始处理、关闭。

## 技术栈

| 组件 | 版本 / 说明 |
| --- | --- |
| Java | 21 |
| Spring Boot | 3.5.16 |
| MyBatis Starter | 3.0.5 |
| MySQL | 5.7 及以上 |
| Session | spring-session-jdbc，会话落库，重启不掉登录 |
| 密码存储 | BCrypt（spring-security-crypto） |
| 日志 | SLF4J + Logback，按天与大小滚动 |
| 接口文档 | springdoc-openapi 2.8.5（Swagger UI） |
| 覆盖率 | JaCoCo 0.8.12 |

## 目录结构

```text
java-basics/                        纯 Java 领域模型与状态机，学习记录，不参与服务运行时
server/                        Spring Boot 主工程（DAY2 起的所有代码都在这里）
  src/main/java/campushelp/
    web/          控制器、请求/响应对象、统一错误响应、@CurrentUserId 解析器
    ticket/       工单业务：状态枚举、权限规则、时间线组装
    user/         账号、角色与批量账号翻译
    persistence/  MyBatis Mapper 与数据库行对象
    exception/    业务异常基类与错误码枚举
    config/       参数解析器注册、密码编码器
    learning/     本地学习用脚手架（连接检查、种子账号、持久化演示）
  src/test/java/             单元测试、MockMvc 测试、真实 MySQL 测试
  sql/                       01-04 建表与索引脚本
  run.ps1                    构建、运行、验收的统一入口
docs/
  stages/                    按天编号的学习文档 DAY1-DAY7 与验收附录
  GIT_WORKFLOW.md            提交约定与忽略规则
.github/workflows/ci.yml     CI：MySQL 服务 + 全量测试 + 报告归档
```

## 学习路线

这个仓库按天推进。`java-basics` 是独立的纯 Java 练习，`server` 起是同一个 Spring Boot 工程的迭代，
所以 DAY3 之后不再新建代码目录，阶段记录统一放在 `docs/stages/`。

| 阶段 | 主题 | 关键产出 |
| --- | --- | --- |
| [DAY1](docs/stages/DAY1-domain-model.md) | 领域模型与状态机 | 输入校验、状态流转、32 项自检 |
| [DAY2](docs/stages/DAY2-spring-boot-and-database.md) | Spring Boot 与数据库 | 启动 Web、MyBatis 插入与回读 |
| [DAY3](docs/stages/DAY3-auth-and-core-flow.md) | 登录、权限与核心流程 | Session + BCrypt、角色校验 |
| [DAY4](docs/stages/DAY4-transaction-and-audit-log.md) | 操作日志与事务 | 状态与日志同事务、故障注入回滚 |
| [DAY5](docs/stages/DAY5-concurrent-accept.md) | 并发接单 | 条件 UPDATE，两个线程一个赢家 |
| [DAY6](docs/stages/DAY6-pagination-and-index.md) | 分页与索引 | 复合索引、真实 EXPLAIN |
| [DAY7](docs/stages/DAY7-timeline.md) | 工单时间线 | 一对多查询、消除 N+1 |

完整索引与附录见 [docs/stages](docs/stages/README.md)。

## 快速开始

### 1. 环境

- JDK 21（`JAVA_HOME` 指向它；`run.ps1` 依次尝试标准安装目录、`JAVA_HOME`，不再写死路径）
- Maven 3.9+（`mvn` 在 `PATH` 中）
- MySQL 5.7+，默认端口 3306

### 2. 建库建表

按顺序执行。`04` 只需一次，重复执行会因索引同名报错。

```sql
source server/sql/01-ticket.sql;
source server/sql/02-app-user.sql;
source server/sql/03-ticket-log.sql;
source server/sql/04-ticket-student-index.sql;
```

Spring Session 的两张表由应用启动时自动创建（`spring.session.jdbc.initialize-schema=always`）。

### 3. 配置数据库连接

```powershell
Copy-Item server/database-local.properties.example server/database-local.properties
```

在副本里填写本机账号密码。该文件已被 `.gitignore` 排除，**不要提交**。

### 4. 生成种子账号

```powershell
.\server\run.ps1 -SeedUsers
```

种子账号仅用于本地演示，账号与口令见 [DAY3](docs/stages/DAY3-auth-and-core-flow.md)。生产环境必须替换。

### 5. 启动

```powershell
.\server\run.ps1              # 默认 8080，profile 固定为 mysql
.\server\run.ps1 -Port 8081
```

所有控制器都依赖数据源，**未配置数据库时应用会直接启动失败**，这是预期行为。

## 接口

启动后可打开 Swagger UI：<http://localhost:8080/swagger-ui/index.html>
（OpenAPI JSON：<http://localhost:8080/v3/api-docs>）

| 方法与路径 | 说明 | 成功状态 |
| --- | --- | --- |
| POST `/auth/login` | 登录，写入 Session | 200 |
| GET `/auth/me` | 当前登录用户编号 | 200 |
| POST `/auth/logout` | 使 Session 失效 | 200 |
| POST `/tickets` | 学生提交工单 | 201 |
| GET `/tickets/me?page&size` | 学生本人分页列表 | 200 |
| GET `/tickets/{id}` | 工单详情（参与者可见） | 200 |
| GET `/tickets/{id}/timeline` | 工单与全部操作日志（参与者可见） | 200 |
| GET `/tickets/pending?page&size` | 待接单分页列表，FIFO 排序 | 200 |
| GET `/tickets/processing/me?page&size` | 本人处理中分页列表 | 200 |
| POST `/tickets/{id}/accept` | 工作人员接单 | 204 |
| POST `/tickets/{id}/start` | 负责人开始处理 | 204 |
| POST `/tickets/{id}/close` | 负责人关闭 | 204 |

客户端提交的 `studentId`、`workerId`、`role` **不参与身份判断**，身份一律取自 Session。

## 状态机

```text
PENDING ──accept──> ACCEPTED ──start──> PROCESSING ──close──> CLOSED
```

状态由 `TicketStatus` 枚举定义，数据库以枚举名存储；日志动作由 `TicketAction` 枚举定义。
迁移由 SQL 条件更新的 `WHERE` 子句在数据库侧裁定，不靠应用层加锁。

## 错误码

| 状态码 | code | 含义 |
| --- | --- | --- |
| 400 | `INVALID_PARAMETER` / `VALIDATION_FAILED` | 参数不合法或字段校验失败 |
| 401 | `UNAUTHORIZED` | 未登录或登录失效 |
| 403 | `FORBIDDEN` | 角色不符（例如学生调用工作人员接口） |
| 404 | `NOT_FOUND` | 资源不存在，**或无权访问**（两者不区分，防止枚举） |
| 409 | `STATE_CONFLICT` | 状态冲突，例如重复接单、重复关闭 |
| 500 | `INTERNAL_ERROR` | 未预期异常，响应不含堆栈，堆栈仅进服务端日志 |

统一响应体：`{code, message, path, timestamp}`。成功响应仍返回业务对象本身，不做包裹。

## 测试

```powershell
.\server\run.ps1 -PackageOnly                       # 单元测试，数据库测试自动跳过
.\server\run.ps1 -CheckPaging -PackageOnly          # 分页专项
.\server\run.ps1 -CheckLogs -PackageOnly            # 事务与并发接单
.\server\run.ps1 -CheckTimeline -PackageOnly        # 时间线
.\server\run.ps1 -CheckInsert -CheckUsers -PackageOnly   # Mapper 与账号
```

真实 MySQL 测试在事务中执行并回滚，不污染学习数据。

**当前状态：84 项全部通过**（单元 / MockMvc / 真实 MySQL），行覆盖 65.2%，其中
`TicketService` 行覆盖 98%、`UserService` 77%。覆盖率报告生成在 `server/target/site/jacoco/`。

## 设计要点

1. **并发接单不靠锁。** `UPDATE ... WHERE id = ? AND status = 'PENDING'` 把并发裁决交给
   InnoDB 行锁，两个工作人员同时接单只有一个更新行数为 1。测试用两个线程与起跑门验证，
   断言成功数为 1，且负责人与唯一 ACCEPT 日志的操作人一致。
2. **状态更新与操作日志同事务。** 日志写入失败时状态必须回滚；测试通过注入故障证明，
   移除 `@Transactional` 后同一用例立即失败。
3. **N+1 治理。** 时间线要显示操作人账号，逐条查用户会变成 1+N 次查询。改为一次
   `IN` 批量查询并按 ID 去重，用 `verify(userService, times(1))` 把查询次数锁进测试。
4. **会话落库。** `spring-session-jdbc` 把会话写入 MySQL，应用重启后登录态仍在，
   多实例部署可共享会话。已用「登录 → 杀进程 → 重启 → 复用同一 Cookie」实测通过。
5. **索引以真实执行计划为准。** 学生列表使用 `(student_id, created_at, id)` 复合索引，
   记录创建前后的 `EXPLAIN` 对比；小数据量下优化器仍可能选择全表扫描，因此不声称性能提升倍数。

## 已知限制

- 分页使用 `LIMIT ... OFFSET`，数据量增大后深分页会变慢，尚未改为游标分页。
- 防 CSRF 仅依靠 `SameSite=Strict` 与 `HttpOnly`，未引入 CSRF Token。
- 没有密码重置、账号审计与工单附件。
- `java-basics/` 是学习记录，不参与服务运行时。

## 许可

[MIT](LICENSE)
