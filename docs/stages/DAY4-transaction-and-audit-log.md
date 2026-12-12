# 第四阶段：操作日志与事务

## 学习目标

将接单的状态更新和操作记录插入放在同一个业务事务中：成功时两者都保存，日志写入失败并抛出运行时异常时，状态更新也必须回滚。

## 当前已准备的内容

- sql/03-ticket-log.sql 已创建 ticket_log，使用支持事务的 InnoDB。
- TicketLogRow 保存日志字段，TicketLogMapper.insert 保存一条日志并回填日志编号。
- TicketService 已通过构造器接收 ticketLogMapper。
- 真实 MySQL 测试已验证日志的四个业务字段、生成的编号和微秒时间精度，测试数据自动回滚。
- 原有 17 项普通单元测试通过。

| 日志字段 | Java 类型 | 含义 |
| --- | --- | --- |
| id | Long | 数据库生成的日志编号 |
| ticketId | Long | 被操作的工单编号 |
| operatorId | Long | 当前操作人编号 |
| action | String | 操作类型，本次接单使用 ACCEPT |
| createdAt | LocalDateTime | 操作发生时间 |

ACCEPT 表示接单动作，ACCEPTED 表示工单状态，两个字段用途不同。

接单、开始处理、关闭分别写入 ACCEPT、START、CLOSE 日志；三个 Service 方法均添加 Spring 的 @Transactional。历史工单 12、37 已关闭，不会因此自动补出日志。

## 已完成：接单日志与事务

在 TicketService.acceptTicket 的条件更新成功后组装 TicketLogRow：工单编号来自 ticketId，操作人来自 currentUserId，动作固定为 ACCEPT，时间由服务端生成。Java 参数名区分大小写，ticketId 中的 I 是大写。

日志写入放在 rows == 0 的异常判断之后；接单失败时不写成功日志。@Transactional 覆盖 Service 的整个接单方法，使条件更新和日志插入位于同一个事务。运行时异常从该方法向外抛出，Spring 进行回滚。

2026-12-08 已通过以下真实 MySQL 业务测试：

1. 接单成功后状态为 ACCEPTED、负责人正确，且新增一条 ACCEPT 日志。
2. 同一工单再次接单失败，成功日志条数不增加。
3. 权限检查失败时，工单与日志均不变化。
4. 故意在真实日志插入之后抛出运行时异常，接单更新回滚为 PENDING，负责人恢复为空，刚插入的日志也回滚。

开始处理的三项业务测试也已通过：成功并重复请求时只保留一条 START 日志；日志写入后抛异常时，状态恢复为本次操作前的 ACCEPTED，保留之前已提交的 ACCEPT 日志；非负责人操作时不改变状态、不新增日志。回滚恢复的是当前事务开始前的数据，不会撤销以前已经提交的接单事务。

关闭的三项业务测试已通过：完整流转后保存 ACCEPT、START、CLOSE 三条日志，重复关闭不新增日志；关闭日志写入后抛异常时，状态恢复为 PROCESSING，保留之前的 ACCEPT、START 日志；非负责人关闭失败且不新增日志。

本次曾实际验证缺少 @Transactional 的关闭方法：关闭日志写入后抛异常，断言预期 PROCESSING，数据库实际为 CLOSED。补上该方法的注解后同一测试通过，说明其他方法上的事务注解不会自动给关闭操作提供事务边界。

TicketLogMapperTest 使用测试自身的事务验证参数绑定。新增 TicketAcceptanceTransactionTest 直接调用 Spring 管理的 Service，测试方法自身没有 @Transactional，并在调用前断言没有测试事务。测试专用日志包装器委托真实 Mapper 插入，再按测试开关抛异常，避免用假的 SQL 结果证明回滚。

业务测试使用自动生成编号的新工单，每个测试结束后仅清理该工单及其日志。历史工单不会被用作回滚测试数据。

## 验证命令

以下命令由助手执行即可，学员重点完成业务代码和理解失败场景。

```powershell
.\server\run.ps1 -CheckLogs -PackageOnly
.\server\run.ps1 -PackageOnly
```

第一条运行日志 Mapper 的 1 项数据库测试及 Service 的 11 项业务事务与并发测试，合计 12 项，已验证通过。第二条运行普通单元测试，数据库测试默认跳过；接入分页后普通单元测试增加为 27 项。分页专项验证见 [DAY6](DAY6-pagination-and-index.md)。

## 继续学习

思考：如果在事务方法内部 catch 住日志异常，再正常返回，Spring 是否还能通过向外抛出的异常决定回滚？如何让调用方知道业务失败？

下一阶段学习并发接单，实际用例已通过：两个工作人员接同一工单只有一个成功，工单负责人和唯一 ACCEPT 日志中的操作人一致。事务负责状态与日志一起提交，条件 UPDATE 负责在写入时检查接单资格。线程池、Future 和 CountDownLatch 的学习说明见 [DAY5](DAY5-concurrent-accept.md)。
