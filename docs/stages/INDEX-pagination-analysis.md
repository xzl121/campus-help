# 学生工单分页索引：2026-12-09

## 查询与索引

学生列表按 student_id 等值筛选，按 created_at DESC、id DESC 排序。索引为一个三列复合索引：

```sql
CREATE INDEX idx_ticket_student_created_id
ON ticket (student_id, created_at, id);
```

student_id 是数据库列名，studentId 是 Mapper 参数名。id 主键索引用于按工单编号查找，不能代替本次按学生筛选的索引设计。完整迁移语句在 sql/04-ticket-student-index.sql，已对本地数据库执行一次；不要重复执行 CREATE INDEX。

## 真实执行计划

MySQL 5.7.43-log，campus_help.ticket，当次检查共 3 行，查询 student_id=1001，第一页 size=10、offset=0。创建前只有 PRIMARY(id)。

| 查询 | 阶段 | type | possible_keys | key | rows（估算） | Extra |
| --- | --- | --- | --- | --- | --- | --- |
| 分页 | 创建前 | ALL | NULL | NULL | 3 | Using where; Using filesort |
| 分页 | 创建后 | ALL | idx_ticket_student_created_id | NULL | 3 | Using where; Using filesort |
| 总数 | 创建前 | ALL | NULL | NULL | 3 | Using where |
| 总数 | 创建后 | ref | idx_ticket_student_created_id | idx_ticket_student_created_id | 3 | Using index |

possible_keys 是候选索引，key 才是实际选择的索引。分页查询已有可用候选索引，但优化器在当前数据下仍选择全表扫描并额外排序。没有用 FORCE INDEX 改变这一结果。

总数查询已使用复合索引的 student_id 前缀，Using index 表示本查询可直接从索引取得需要的信息。分页还要读取标题、描述等其他列，执行成本与 COUNT(*) 不同。索引存在不等于所有查询必定使用它。

本次只有 3 行数据，未进行耗时基准测试，不能声称性能提升若干倍；rows 是估算检查行数，不是实际返回行数。Using filesort 表示额外排序，不能单凭名称断言发生磁盘排序。

## 复查方式

在项目根目录运行以下只读检查，不输出本地数据库账号密码：

```powershell
& 'C:\Program Files\Java\jdk-21\bin\java.exe' --class-path '.tools/m2/com/mysql/mysql-connector-j/8.4.0/mysql-connector-j-8.4.0.jar' 'server/tools/ExplainStudentTicketQuery.java' 'server/database-local.properties' '1001'
```

该工具默认只读。显式追加 --create-index 会先检查同名索引列顺序，再按需创建本节唯一指定的索引；已存在且列顺序正确时直接复用。

## 学习检查点

能区分数据库列名与 Java 参数名；能解释复合索引列顺序；能区分 possible_keys 与 key；能根据实际执行计划描述结果，不把建索引当作性能结论。

## 创建索引后的功能验证

2026-12-09 执行 .\server\run.ps1 -CheckPaging -PackageOnly：21 项测试通过，0 失败、0 错误、0 跳过，构建成功。其中 2 项真实 MySQL 测试检查分页顺序、总数、空页和学生数据隔离；其余为 Service 与 Controller 测试。
