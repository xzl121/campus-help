# 第六阶段：学生工单列表分页

## 已实现的接口

GET /tickets/me?page=1&size=10。省略参数时默认第 1 页、每页 10 条。page 必须大于等于 1，size 范围为 1～50。非法范围返回 400，非数字参数也返回 400。

响应现为 TicketPageResponse 对象，包含 total、page、size、items。items 是当前页的 JSON 数组，没有记录或页码超出已有数据时 items=[]。total 表示该学生全部工单的数量，空页不代表总数为 0。总页数尚未作为独立字段返回。

例如，测试数据共 5 条、请求 page=4&size=2 时，响应为 {"total":5,"page":4,"size":2,"items":[]}。原来直接遍历响应数组的调用方，现在需要读取响应的 items 字段。

## 执行流程

1. Controller 用 @RequestParam 读取 page、size，用 Session 读取当前用户编号。
2. Service 确认学生身份，调用学员编写的 calculateOffset 校验范围并计算跳过条数。
3. offset 使用 (long) (page - 1) * size，在乘法之前转换成 long。
4. Service 使用同一当前学生编号查询 COUNT(*) 总数和当前页记录；分页 SQL 使用 ORDER BY created_at DESC, id DESC 和 LIMIT size OFFSET offset。
5. Service 将当前页数据库记录转换为响应对象，返回 new TicketPageResponse(total, page, size, result)。读取方法使用 @Transactional(readOnly=true)，把这次读取放在同一个数据库事务中。

同一时间可能有多张工单，用 id 作为第二个排序条件，使排序确定。客户端传来的其他 studentId 不决定身份，查询仍使用 Session 编号。

分页基于查询时的数据。用户翻页期间发生新插入时，OFFSET 分页的页边界可能移动；当前尚未实现跨请求快照或游标分页。

## 验证

```powershell
.\server\run.ps1 -CheckPaging -PackageOnly
```

2026-12-10 最新验证通过 34 项检查：TicketServiceTest 20 项，TicketPaginationControllerTest 10 项，TicketPaginationTest 4 项。Controller 测试包含学生分页 4 项和工作人员分页 6 项。

Service 测试覆盖非法范围不访问工单 Mapper、第二页 offset、最大 int 页码不会导致 offset 溢出，并检查分页元数据。Controller 测试覆盖默认参数、显式参数、包装后的 JSON 字段、400 响应、非数字页码和 Session 身份。

真实 MySQL 测试创建独立学生和工单，并在测试结束后回滚。固定数据集验证相同时间的排序、相邻页不重复、最后一页不足 size、超范围空页、学生数据隔离，以及非常大 offset 的参数绑定。历史工单不参与测试造数。

## 已完成：总条数与分页响应对象

已准备 countByStudentId：SELECT COUNT(*) FROM ticket WHERE student_id = #{studentId}，不带 LIMIT 或 OFFSET。真实 MySQL 测试已验证不同学生分别统计、空结果为 0、翻页不改变总数；21 项分页相关检查通过。

TicketPageResponse 已接入 Service 和 Controller，返回类型和测试同步更新，21 项分页相关检查均通过。总数与当前页记录数量是两个概念，不能用 result.size() 代替 COUNT(*)。真实数据库测试检查每一页的 total、page、size、items，包括最后一页和超范围空页。

2026-12-09 已创建学生分页复合索引，并复查真实 EXPLAIN 与 21 项分页相关测试。创建前后计划及小数据量下的限制见 [索引分析记录](INDEX-pagination-analysis.md)。

## 工作人员处理中工单分页：Mapper 与 Service

2026-12-10 新增 TicketMapper.findProcessingByWorkerId(workerId, offset, size) 与 countProcessingByWorkerId(workerId)。两条 SQL 都按 assignee_id 和 PROCESSING 筛选；列表按 created_at DESC、id DESC 排序，再用 LIMIT 和 OFFSET 取当前页。

新增 TicketService.listMyProcessing(currentUserId, page, size)，流程为工作人员权限检查、复用 calculateOffset 校验参数、查询总数及列表、复用 toDetailResponse 转换、返回 TicketPageResponse。方法使用 @Transactional(readOnly=true)。空页保留符合条件的 total，items 返回空列表。

新增测试覆盖学生或未登录时拒绝查询、非法分页范围不访问工单 Mapper，以及真实 MySQL 下的负责人和状态筛选、时间与编号排序、末页、超范围空页、其他工作人员数据隔离和大 offset。数据库测试创建独立用户和工单并在结束后回滚。

## 工作人员分页 HTTP 接口

2026-12-10 已在 TicketController 注册 GET /tickets/processing/me?page=1&size=10，默认 page=1、size=10。Controller 从 Session 读取 currentUserId，然后调用 ticketService.listMyProcessing(currentUserId, page, size)。客户端提交的 workerId 不参与身份判断。

返回 TicketPageResponse（total、page、size、items）。未登录由 Service 拒绝并映射为 401；非工作人员为 403；非法分页范围或非数字参数为 400。没有符合条件的数据时返回 200 和空 items 数组；超范围空页保留真实 total。

新增 6 项 MockMvc 检查，验证默认参数与 Session 身份、显式分页与空页 JSON、未登录、角色不符、非法范围和非数字参数。MockMvc 测试使用模拟 Service，验证 HTTP 参数绑定、响应和异常映射；实际查询和隔离由独立的真实 MySQL 分页测试验证。执行 .\server\run.ps1 -CheckPaging -PackageOnly 后 34 项通过，0 失败、0 错误、0 跳过，构建成功。
