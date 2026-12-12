# 第七阶段：工单时间线与一对多查询

## 为什么现在做这个

前六个阶段已经把状态机、事务、并发、分页做通了，但有三处真实缺口，都指向同一件事：**我们一直在写日志，却从来没有读过日志**。

| 缺口 | 证据 | 后果 |
| --- | --- | --- |
| 日志只写不读 | TicketLogMapper 只有 insert，没有任何查询方法 | Day4/Day5 写的 ACCEPT、START、CLOSE 三条记录留在库里，界面看不到 |
| 工作人员看不到工单详情 | TicketService.getDetailForStudent 第 51 行要求 STUDENT | 工作人员接了单，却无法通过接口读取工单的完整内容 |
| 待接单列表无分页 | TicketMapper.findPending 无 LIMIT | Day6 只给学生列表和处理中列表做了分页，这条漏了 |

本阶段先解决前两条，第三条留作收尾练习（10 分钟，复用 calculateOffset）。

## 本阶段要交付的接口

```text
GET /tickets/{ticketId}/timeline
作用：工单详情 + 该工单的全部操作日志，按发生顺序排列
```

响应结构：

```json
{
  "ticket": { "id": 38, "title": "宿舍断网", "status": "CLOSED", "assigneeId": 2001, "...": "..." },
  "logs": [
    { "operatorId": 2001, "action": "ACCEPT", "createdAt": "2026-12-12T10:01:02.123456" },
    { "operatorId": 2001, "action": "START",  "createdAt": "2026-12-12T10:05:40.654321" },
    { "operatorId": 2001, "action": "CLOSE",  "createdAt": "2026-12-12T11:20:08.000001" }
  ]
}
```

## 检查点一：日志查询 Mapper

在 TicketLogMapper 中新增查询方法。**这一段请你写**，规格如下：

| 项 | 要求 |
| --- | --- |
| 方法签名 | `List<TicketLogRow> findLogsByTicketId(@Param("ticketId") Long ticketId);` |
| 查询列 | id, ticket_id, operator_id, action, created_at |
| 过滤条件 | ticket_id = #{ticketId} |
| 排序 | `ORDER BY created_at ASC, id ASC` |
| 分页 | 不加。单张工单最多产生 3 条日志，硬性上限明确，加分页只会增加复杂度 |

**排序必须带 id 兜底**，原因和 Day6 的 `created_at DESC, id DESC` 完全对称：created_at 是 DATETIME(6)，精确到微秒，两条日志理论上可能落在同一微秒。只按时间排序时并列行的顺序由执行计划决定，同一请求两次可能返回不同顺序。

## 检查点二：Timeline 响应对象

新建 `web/TicketTimelineResponse.java`。这个类是纯数据载体，不会写错，骨架直接给你：

```java
package campushelp.web;

import java.time.LocalDateTime;
import java.util.List;

public record TicketTimelineResponse(
        TicketDetailResponse ticket,
        List<LogItem> logs
) {
    public record LogItem(
            Long operatorId,
            String action,
            LocalDateTime createdAt
    ) {
    }
}
```

注意这里用了**嵌套 record**：LogItem 只服务于时间线，属于 Timeline 的组成部分，没有独立存在的意义。放在外面会污染 web 包；嵌在里面，读代码的人一眼知道"这条日志是时间线的一部分"。

同理，**不要把 TicketLogRow 直接返回给客户端**。理由和 Day3 不返回 AppUserRow 一样：Row 是数据库形状的载体，包含 id、ticketId 这类客户端不需要、也不该依赖的字段。数据库改一个列名，应该只影响 Row，不应该影响接口契约。

## 检查点三：权限规则改成"参与者可见"

现在的 `getDetailForStudent` 名字里带角色，是设计上的坏味道——方法名一旦写死角色，第二个角色想复用就必须复制一份。本阶段把它改成与角色无关的规则：

| 角色 | 与工单的关系 | 结果 |
| --- | --- | --- |
| 未登录 | — | 401 |
| STUDENT | 提交人本人 | 允许 |
| STUDENT | 不是提交人 | 403 |
| WORKER | 该工单负责人 | 允许 |
| WORKER | 非负责人，且状态为 PENDING | 允许（待接单的工单必须能看到内容，否则无法判断接不接） |
| WORKER | 非负责人，且状态不是 PENDING | 403 |

**这一段请你写。** 建议先写一个私有方法：

```java
private TicketRow loadVisibleTicket(Long ticketId, Long currentUserId) {
    // 1. 判空 → UnauthorizedException
    // 2. 查库 → null 则 TicketNotFoundException
    // 3. 查当前用户角色
    // 4. 按上表放行或抛 TicketForbiddenException
    // 5. 返回查到的 TicketRow，避免调用方重复查库
}
```

然后 `getDetail` 和 `getTimeline` 都复用它。**返回 TicketRow 而不是 void**，是为了让上层不用为了拿数据再查一次——同一个请求里对同一行的两次 findById，是白白多出来的一次往返。

顺序上有个安全细节：现有约定是**先查存在性（404），再判归属（403）**，也就是已登录用户可以通过状态码区分"工单不存在"和"工单存在但不是你的"。这在校园内部系统可接受；如果换成对外接口，正确做法是对无权访问的工单统一返回 404，避免被人枚举出哪些 id 真实存在。

## 检查点四：Service 组装

```java
@Transactional(readOnly = true)
public TicketTimelineResponse getTimeline(Long ticketId, Long currentUserId) {
    // 1. loadVisibleTicket 拿到工单（含权限判断）
    // 2. findLogsByTicketId 拿日志
    // 3. 映射成 LogItem 列表
    // 4. new TicketTimelineResponse(toDetailResponse(ticket), items)
}
```

`@Transactional(readOnly = true)` 在这里的作用要说准：它**不是**"禁止写入"的硬性锁，而是给驱动和连接池的一个提示——本次事务只读，可以走只读连接、可以跳过某些写优化。对 MySQL + InnoDB，它在默认隔离级别下的实际收益有限，但语义价值明确：读方法标了只读，别人 review 时不必再判断这个方法会不会改数据。

真正的作用点是**两条查询落在同一个事务里**，因此看到的是同一时刻的一致快照。这里两条 SQL 之间没有写操作，一致性影响很小；但如果以后在中间加了"日志超过 50 条就归档"这类逻辑，事务边界就开始有意义了。

## 检查点五：一列日志条数，暴露 N+1

做完时间线，再做一个看似简单的东西：**学生列表里每张工单带一个 `logCount`**。

最直观的写法是：

```java
for (TicketRow ticket : tickets) {
    long count = ticketLogMapper.countByTicketId(ticket.getId());  // 每次循环一次 SQL
    items.add(toPageItem(ticket, count));
}
```

这段代码在 3 条数据上跑得好好的，在 1 万条上就是灾难。一页 10 条工单，SQL 次数 = 1（列表）+ 10（逐条计数）= **11 次网络往返**。这种"1 次主查询 + N 次子查询"的模式叫 **N+1 查询问题**。

正确写法是批量：

```java
List<Long> ticketIds = tickets.stream().map(TicketRow::getId).toList();
List<LogCountRow> counts = ticketLogMapper.countLogsByTicketIds(ticketIds);  // 1 次
```

```sql
SELECT ticket_id, COUNT(*) AS total
FROM ticket_log
WHERE ticket_id IN (...)
GROUP BY ticket_id
```

总次数 = 2，与每页条数无关。

**这一段请你写**：`countByTicketId`（单条，用于对照实验）、`countLogsByTicketIds`（批量）、以及对应的 Row 类。`IN` 子句用 `<foreach>` 或 `@Select` 配合 `IN <foreach>`；只有一条 id 时 SQL 仍然合法，不需要特判。

验证不靠人眼，靠断言：

```java
// Mockito：mock 3 张工单，断言逐条版本调了 3 次、批量版本调了 1 次
verify(ticketLogMapper, times(3)).countByTicketId(anyLong());
verify(ticketLogMapper, times(1)).countLogsByTicketIds(anyList());
```

这里的 `verify` 不是在测"代码怎么写"，而是在测**一次业务请求的 SQL 次数**。次数是接口的性能契约，应该被测试锁住。

## 收尾练习：待接单列表分页

`TicketService.listPendingForWorker` 现在是全量返回。复刻 Day6 的写法：

1. Mapper 加 `findPendingPage(offset, size)` 和 `countPending()`；
2. Service 复用 `calculateOffset(page, size)`；
3. Controller 加 `@RequestParam(defaultValue = "1") int page`、`size`；
4. 返回类型从 `List` 改成 `TicketPageResponse`。

注意排序方向：待接单列表是**先来先服务**，用 `ORDER BY created_at ASC, id ASC`，和学生列表的 DESC 相反。方向写反不会报错，只会让"最早的工单永远排在最后"，属于静默业务错误。

## 易错点清单

1. `ORDER BY created_at` 不带 id，同微秒并列时顺序不稳定。
2. 把 `TicketLogRow` 直接序列化给客户端，暴露 ticket_id 等内部字段。
3. 在循环里查库，且因为数据少而看不出问题——必须用 SQL 次数断言锁住。
4. `@Transactional` 加在私有方法上无效：Spring 的代理只拦外部调用，同类内部调用不经过代理。
5. 权限判断写成"先判角色再判归属"，导致工作人员永远进不去，规则看似对、行为全错。
6. `page` 算 offset 时忘记 `(long)` 强转，`(page - 1) * size` 在 int 上溢出（Day6 已踩过，复用同一份 calculateOffset 就不必重踩）。

## 自检题

用自己的话回答，不要念代码：

1. 为什么日志表按 `created_at ASC, id ASC` 排，而工单列表按 `DESC` 排？两个场景的业务语义差在哪？
2. `@Transactional(readOnly = true)` 到底保证了什么、没保证什么？
3. 把 `getDetailForStudent` 改成 `getDetail` 之后，权限判断的位置从"方法名"移到了"规则表"，这个改动的好处和不便分别是什么？
4. 如果一个课程设计里有 100 个学生、每人 20 张工单，用 N+1 写法渲染一页 10 条，SQL 次数是多少？改成批量后是多少？
5. 为什么"待接单列表必须让非负责人的工作人员看到工单详情"，而"处理中的工单不允许其他工作人员看"？

## 验收结果：2026-12-12 已完成

三处"请你写"的代码与测试已全部落地，`run.ps1` 已接入开关：

```powershell
.\server\run.ps1 -CheckTimeline -PackageOnly
```

| 测试类 | 项数 | 覆盖 |
| --- | --- | --- |
| TicketTimelineServiceTest | 12 | 权限矩阵七种情况、日志顺序映射、批量查询去重、待接单分页 |
| TicketTimelineTest | 4 | 真实 MySQL：三条日志顺序、操作人账号翻译、他人不可见、FIFO 分页 |
| TicketTimelineControllerTest | 6 | 200 JSON 结构、401、403、404、分页对象、非法范围 |

全量回归 **84 项通过**（原有 62 项 + 本阶段 22 项），0 失败、0 错误、0 跳过。

真实 HTTP 端到端（端口 18082）：

1. student01 登录 → 创建工单 114 → worker01 接单、开始处理、关闭，三次均返回 204。
2. `GET /tickets/114/timeline` 返回状态 CLOSED、负责人 2001，三条日志依次为
   ACCEPT → START → CLOSE，`operatorAccount` 已由批量查询翻译为 `worker01`。
3. 未登录返回 401；student02 读他人工单返回 404（与"工单不存在"不可区分）；不存在工单返回 404。
4. `GET /tickets/pending?page=1&size=3` 返回 `{total,page,size,items}`，FIFO 顺序正确。

### 与设计稿的偏差（诚实记录）

- **N+1 的落点改了**：原稿想在列表里加 `logCount`，但那需要改动 `TicketPageResponse`
  的泛型结构，会波及 34 项既有测试。真实需求出现在时间线上——日志要显示操作人账号而非编号，
  逐条查用户就是 N+1。因此把批量查询放在 `UserService.findAccountsByIds`，
  断言为 `verify(userService, times(1)).findAccountsByIds(...)`，列表响应保持原样。
- **`countByTicketId` / `countLogsByTicketIds` 未实现**：没有对应的真实业务需求，
  为避免造一个只被测试使用的死方法，改为上述方案。
- **`findPending` 已删除**，替换为 `findPendingPage` + `countPending`；唯一的旧调用点
  `TicketMapperInsertTest` 同步改为 `findPendingPage(0, 100)`。
- **`TicketLogMapper` 不能再被 lambda 实现**（方法从 1 个变 2 个），
  `TicketAcceptanceTransactionTest` 的故障注入改为匿名类委托真实 Mapper。

### 仍然存在、本阶段不处理的

1. 工单状态与动作已改为枚举（`TicketStatus` / `TicketAction`），但 `TicketMapper` 的条件 UPDATE
   仍以字符串字面量书写状态；字面量与枚举名的一致性由真实 MySQL 测试兜底。
2. 待接单分页的 `total` 是全局 PENDING 数，不按工作人员维度过滤——业务上正确，
   但数据量大时 `COUNT(*)` 会变慢。

