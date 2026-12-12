# 学习阶段索引

按天推进，每份文档是当天的目标、任务、验收命令与复盘问题。
代码位置固定：`java-basics` 是纯 Java，`server` 起都在 `server/` 这个 Spring Boot 工程里。

| 阶段 | 主题 | 关键产出 |
| --- | --- | --- |
| [DAY1](DAY1-domain-model.md) | 领域模型与状态机 | 输入校验、状态流转、32 项自检 |
| [DAY2](DAY2-spring-boot-and-database.md) | Spring Boot 与数据库 | 启动 Web、MyBatis 插入与回读、进程结束数据仍在 |
| [DAY3](DAY3-auth-and-core-flow.md) | 登录、权限与核心流程 | Session + BCrypt、角色校验、401 / 404 / 409 语义 |
| [DAY4](DAY4-transaction-and-audit-log.md) | 操作日志与事务 | 状态与日志同事务、故障注入验证回滚 |
| [DAY5](DAY5-concurrent-accept.md) | 并发接单 | 起跑门 + 条件 UPDATE，两个线程只有一个赢家 |
| [DAY6](DAY6-pagination-and-index.md) | 分页与索引 | COUNT 与列表分离、复合索引、真实 EXPLAIN |
| [DAY7](DAY7-timeline.md) | 工单时间线 | 一对多查询、参与者可见、批量翻译消除 N+1 |

## 附录

- [核心流程验收记录](ACCEPTANCE-core-flow.md)：真实 HTTP 接口的状态流转与权限边界
- [分页索引分析](INDEX-pagination-analysis.md)：复合索引创建前后的 EXPLAIN 对比

## 怎么读

想快速了解项目做了什么，先看根目录 [README](../../README.md)；
想跟着做一遍，从 DAY1 按顺序读，每阶段末尾都有验收命令和自检题。
