# 第二天：Spring Boot、MyBatis 与数据库

## 当天路线

1. 启动 Spring Boot，用 HTTP 请求调用一个 Controller。
2. 配置本地数据库连接，建立专用学习库和工单表。
3. 实现插入和按编号查询的 Mapper，验证主键回填和字段映射。
4. 重启应用后再次查询，确认数据保留。

第一天的业务代码仍在 day1。已有用于连接检查的 DatabaseProbeMapper；工单插入和按编号查询的 SQL 已补入 TicketMapper，测试命令见下方。

## 工具与版本

- Java 21。
- Spring Boot 3.5.16。
- MyBatis Starter 3.0.5（官方兼容范围包含 Spring Boot 3.2—3.5）。
- MySQL Connector/J 8.4.0；本机检测到 MySQL57 服务运行，连接仍需实际验证。
- Maven 3.9.16 放在工作区的 .tools 中；没有修改系统 PATH。

检测到系统 JAVA_HOME 与 java 命令使用的版本不同，run.ps1 在运行期间使用 C:/Program Files/Java/jdk-21，并在结束时恢复原进程的 JAVA_HOME。

依赖在 pom.xml 声明，Maven 负责下载、编译和打包。依赖缓存位于工作区 .tools/m2。

## 第一个检查点：启动 Web 应用

在 D:\Help_me_find_work 中执行：

```powershell
.\day2\run.ps1
```

第一次构建需要下载依赖。看到应用启动成功后，保持窗口运行，浏览器打开：

http://localhost:8080/learning/hello

预期 HTTP 200：

```json
{"message":"Hello, campus help!"}
```

默认 basics 配置先验证 Web 应用启动，不加载数据源。这个结果不代表数据库已连接。

Ctrl+C 停止应用。需要更换端口时：

```powershell
.\day2\run.ps1 -Port 8081
```

只编译打包、不启动：

```powershell
.\day2\run.ps1 -PackageOnly
```

## 你的第一项任务

阅读 src/main/java/campushelp/web/LearningController.java，新增 GET /learning/project。

返回 JSON：

```json
{"projectName":"校内帮","todayGoal":"保存并查询工单"}
```

可使用 Map.of("键1", "值1", "键2", "值2")。任务只需增加一个方法，原来的 hello 接口继续保留。

停止并重新运行应用后验收。提交新增方法代码、实际请求结果，以及你对两个路径注解如何组合的解释。

## 数据库连接准备

本机检测到 MySQL57 服务在运行并监听 3306。数据库连接需要学习者在本机提供已有账号密码。

进入数据库检查点时，把 database-local.properties.example 复制为 database-local.properties，填写已有数据库账号密码。该本地文件已加入根目录 .gitignore，不要把密码发到聊天中。数据库名暂定 campus_help；建库建表步骤后续一起完成，SQL 不自动执行。

mysql 配置的启动命令（完成数据库准备后使用）：

```powershell
.\day2\run.ps1 -Profile mysql
```

## 第二个检查点：真实连接与建表

1. 用已有数据库工具登录本机 MySQL。
2. 执行 sql/01-ticket.sql，建立专用的 campus_help 库和 ticket 表。
3. 在 database-local.properties 填写实际账号密码，不需要给值加引号。
4. 停止旧应用后运行上述 mysql 配置命令。
5. 必须看到 `Database check passed: SELECT 1 = 1`，才算真实连接通过。只看到 Tomcat 启动不算通过。

SQL 脚本由学习者确认并执行，应用不自动建库或建表。当前连接检查仅执行 SELECT 1，不插入工单。

本机若使用 MySQL 命令行客户端，可在 PowerShell 中运行（用户名按实际账号修改）：

```powershell
& 'C:\Program Files\MySQL\MySQL Server 5.7\bin\mysql.exe' --default-character-set=utf8mb4 -h 127.0.0.1 -P 3306 -u root -p
```

密码在客户端提示时输入。在 MySQL 提示符中执行：

```sql
source D:/Help_me_find_work/day2/sql/01-ticket.sql;
```

连接检查仍不代表工单插入、主键回填和查询映射正确，这些是下一个检查点。

## 第三个检查点：编写工单 Mapper

已提供 persistence/TicketRow.java（字段及 getter/setter）和 persistence/TicketMapper.java（插入与按编号查询）。下面保留实现要求作为复习依据。

TicketRow 只承担数据库数据映射。第一天 Ticket 中的状态规则不会因为持久化类有 setter 而被替代。后续由 Service 将业务操作与持久化连接起来。

先完成 insert 上的 @Insert：

- 表名 ticket。
- 插入 title、description、location、student_id、status、assignee_id、created_at。
- 参数使用 TicketRow 属性名：title、description、location、studentId、status、assigneeId、createdAt。
- 不传 id，由数据库生成，再通过 @Options 写回 ticket.id。

int 返回值表示受影响行数，不是生成的工单编号。编号在 ticket.getId() 中读取。

完成后提交注解 SQL。插入验收通过后继续实现 findById，验证查询结果映射。下方的数据库测试会插入一条样例数据并在测试结束时回滚。

## 实际验收插入 SQL

补好 insert SQL 后，在项目根目录运行：

```powershell
.\day2\run.ps1 -CheckInsert -PackageOnly
```

此命令启用 TicketMapperInsertTest，连接本地 MySQL 验证影响行数、自增编号回填及实际保存的字段。另一个测试插入两条不同工单，再按各自编号查询并核对八个字段。测试数据在测试事务结束时回滚；自增编号可能因此出现空缺，不需要重置。

默认构建跳过该数据库测试，只有 -CheckInsert 才启用。本测试使用测试事务是为了验证 Mapper SQL 并回滚样例数据，不用于证明 Service 自己的事务边界正确。

插入测试使用独立 JDBC 查询核验数据库结果；往返测试使用 findById 验证查询条件和字段映射。两项测试通过并不代表已完成应用重启后的持久化验收。

## 第四个检查点：提交后在新进程中查询

先运行：

```powershell
.\day2\run.ps1 -Profile mysql -Persistence create
```

该命令会新增一条学习样例，并打印 `INSERTED_TICKET_ID=实际编号` 和进程号，随后结束。事务在方法正常返回时提交，样例保留在数据库。每次运行 create 都会新增一条样例。

等待命令成功结束、PowerShell 提示符重新出现后，用刚才的编号运行：

```powershell
.\day2\run.ps1 -Profile mysql -Persistence read -TicketId 这里替换成实际编号
```

第二个进程应打印不同的进程号，并输出 `PERSISTENCE_READ=PASSED`。read 只查询指定样例，不重复插入。

TicketPersistenceDemo 是显式开启的学习入口。普通启动时不执行该演示；create/read 使用非 Web 应用模式，因此不需要手动终止服务器。

本检查证明应用进程结束后数据仍可读取，不涉及 MySQL 服务自身的断电或崩溃恢复测试。
