# 第五阶段：并发接单

## 当前验证结果

2026-12-08，真实 MySQL 的两线程接单测试通过：successes=1、assignee=2001、acceptLogs=1。本次结果中 2001 成功，测试允许下次由 2002 成功，不预设赢家。

实现位于 TicketAcceptanceTransactionTest.concurrentClaimsShouldHaveOneWinnerAndOneMatchingLog。测试调用 Spring 管理的 Service，工作线程分别使用自己的业务事务；测试本身没有外层事务。

每次测试新建一张 PENDING 工单，执行结束后清理该测试工单及日志。

## 要理解的代码

- ExecutorService：管理工作线程，本例线程池大小为 2。
- submit：提交任务，返回 Future。
- Future<Boolean>：表示未来可取得的布尔结果。
- get：等待任务完成并取得结果；两个任务先都提交，再等待结果。
- lambda 表达式：描述交给线程池执行的任务，例如调用接单辅助方法。

## 两个 CountDownLatch

readyGate 初始计数为 2。每个工作线程到达起跑位置时 countDown 一次；主线程通过 await 等待两个线程到齐。

startGate 初始计数为 1。两个工作线程执行 await 等待放行，主线程在确认到齐后 countDown，使计数变为 0，允许两个线程继续调用 Service。

这让两个任务先到齐再放行；它不会规定哪个线程先执行 SQL。测试中的等待设置了超时，异常冲突之外的错误会使 Future.get 抛异常，测试随之失败。

## 数据库判断

UPDATE 的 WHERE 同时检查编号和 PENDING 状态。数据库协调同一行的并发更新；一个事务成功提交后，后续更新不再满足 PENDING 条件，更新行数为 0。

Service 只在更新成功后写 ACCEPT 日志，失败的事务不产生成功日志。

## 验收标准

1. 两个任务中恰有一个返回 true，另一个因 TicketStateException 返回 false。
2. 工单最终为 ACCEPTED，负责人为成功的工作人员。
3. 只存在一条 ACCEPT 日志，日志操作人与工单负责人一致。

当前是两线程业务正确性用例。高并发吞吐、延迟和压力测试需要另行设计测量。

## 运行

```powershell
.\server\run.ps1 -CheckLogs -PackageOnly
```

当前共运行 12 项数据库测试：日志 Mapper 1 项、业务事务与并发 11 项，均通过。命令由助手执行，学员重点理解任务提交、等待结果、起跑门及 SQL 条件的作用。
