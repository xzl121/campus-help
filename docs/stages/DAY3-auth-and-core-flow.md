# 第三天：登录、权限与工单核心流程

## 检查点一：测试账号与密码哈希

项目继续使用 server 下的 Maven 模块。PasswordConfig 提供 BCryptPasswordEncoder Bean。

```powershell
.\server\run.ps1 -Profile mysql -SeedUsers
```

仅显式传入 -SeedUsers 时执行测试账号初始化，命令完成后自动结束。

| 编号 | 账号 | 角色 |
| --- | --- | --- |
| 1001 | student01 | STUDENT |
| 1002 | student02 | STUDENT |
| 2001 | worker01 | WORKER |
| 2002 | worker02 | WORKER |

本地学习账号密码均为 Campus123!。app_user 中保存 BCrypt 哈希，不保存明文。该密码与 MySQL 连接密码是不同用途。

初始化在一个事务中执行。已存在的匹配账号只校验，不重复插入；编号、账号、角色或密码不一致时失败，不覆盖已有记录。程序同时验证正确密码通过、错误密码失败，不打印数据库连接密码或密码哈希。

## 检查点二：账号查询

UserMapper 中已补入参数化账号查询。运行查询验收：

```powershell
.\server\run.ps1 -CheckUsers -PackageOnly
```

该检查读取已预置的 student01、worker01，并查询一个不存在的账号。验证账号过滤、角色枚举、密码哈希映射和无结果时返回 null。

已有 map-underscore-to-camel-case 配置会将 password_hash 映射到 passwordHash；MyBatis 默认枚举处理器将 STUDENT/WORKER 映射到 Role。

authenticate 已实现：查询用户，不存在或密码不匹配时抛 UnauthorizedException("账号或密码错误")，匹配成功则返回用户。

Mapper 负责取数据，Service 验证密码、角色、工单归属和业务状态，Controller 从 Session 读取当前用户编号并调用 Service。HTTP 响应使用专门的响应对象；AppUserRow 包含密码哈希，不直接返回给客户端。

## 已接通的接口

在项目根目录启动使用 MySQL 的应用，默认端口为 8080：

```powershell
.\server\run.ps1 -Profile mysql
```

| 方法与路径 | 用途 | 成功状态码 |
| --- | --- | --- |
| POST /auth/login | JSON 提交 account、password，验证后保存 Session | 200 |
| GET /auth/me | 读取当前登录用户编号 | 200 |
| POST /auth/logout | 使当前 Session 失效 | 200 |
| POST /tickets | 学生提交 title、description、location，返回生成的 id | 201 |
| GET /tickets/me | 学生查看自己的工单分页列表，默认 page=1、size=10，size 最大 50 | 200 |
| GET /tickets/{ticketId} | 查看工单详情，按"参与者可见"判权 | 200 |
| GET /tickets/{ticketId}/timeline | 查看工单与全部操作日志，按"参与者可见"判权 | 200 |
| GET /tickets/pending | 工作人员查看待接单分页列表，默认 page=1、size=10、FIFO 排序 | 200 |
| POST /tickets/{ticketId}/accept | 工作人员接单 | 204 |
| POST /tickets/{ticketId}/start | 负责人开始处理 | 204 |
| POST /tickets/{ticketId}/close | 负责人关闭工单 | 204 |

后续请求需要携带登录时取得的 Session Cookie。客户端提交的 studentId、workerId、role 不能决定当前身份；接口从 Session 读取 userId，Service 根据数据库记录判断权限。

响应编码已在 application.properties 中配置为 UTF-8，并强制在响应中声明字符集。该配置已用 Windows PowerShell 5.1 的 Invoke-RestMethod 验证，避免正确的中文 UTF-8 JSON 被客户端错误解码。发送中文请求时仍应将 JSON 转成 UTF-8 字节数组。应用重启后，内存中的 Session 失效，需要重新登录。

## 状态与权限规则

```text
PENDING → ACCEPTED → PROCESSING → CLOSED
```

接单同时设置负责人；开始处理和关闭保留负责人。只有工作人员能接单，只有负责人能开始处理、关闭。开始处理和关闭使用同一条 UPDATE 检查工单编号、旧状态和负责人。

更新方法返回受影响行数：1 表示更新了一条记录，0 表示没有记录符合条件；这个值不是工单编号。插入生成的编号由 MyBatis 回填到 TicketRow.id。

| 状态码 | 含义 |
| --- | --- |
| 400 | 请求内容不符合必填或长度要求等参数校验 |
| 401 | 没有有效登录身份 |
| 403 | 角色不符，例如学生调用工作人员接口 |
| 404 | 资源不存在，或无权访问该资源（两者不区分，防止枚举工单编号） |
| 409 | 归属检查通过后，条件更新发现状态不符 |

> 2026-12-12 调整：原先"访问他人工单返回 403"改为统一返回 404。403 只保留给角色不符，
> 避免已登录用户凭状态码逐个试编号，枚举出全站工单。详见 [DAY7](DAY7-timeline.md)。

非负责人查看已被接走的工单返回 404。重复接单、负责人重复开始处理、负责人重复关闭返回 409。关闭后不能再次接单或开始处理。学生列表现返回分页对象：没有工单时为 200、total=0、items=[]；页码超范围时 items=[]，total 仍表示学生全部工单数。详见 [DAY6](DAY6-pagination-and-index.md)。

## 独立验收任务

1. 学生 student01 登录并提交一张新工单，记录返回的 id。
2. 用学生 Session 查询详情和自己的列表，确认状态 PENDING、负责人为 null。
3. 工作人员 worker01 用自己的 Session 查看待接单列表，接下该工单。
4. 学生查询详情，确认状态 ACCEPTED、负责人 2001，待接单列表不再包含它。
5. 负责人开始处理，再关闭；学生查询状态依次为 PROCESSING、CLOSED。
6. 用 student02 读取该工单应返回 403；用 worker02 开始处理或关闭应返回 403。
7. 负责人重复关闭、对已关闭工单重新开始处理应返回 409，详情仍为 CLOSED。
8. 退出后查询当前身份应返回 401。

学习工单 12 已走完上述状态流程，当前为 CLOSED、负责人 2001。重复练习应创建新工单并使用新返回的 id。

2026-12-03 已完成学员新建工单 37 的接单、开始处理和关闭验收，最终为 CLOSED、负责人 2001。实际接口结果和权限检查记录见 [ACCEPTANCE](ACCEPTANCE-core-flow.md)。

## 自动测试

运行普通单元测试并打包；数据库测试默认跳过：

```powershell
.\server\run.ps1 -PackageOnly
```

运行两个 Mapper 测试类，验证真实 MySQL 查询、插入、接单、开始处理和关闭：

```powershell
.\server\run.ps1 -CheckInsert -CheckUsers -PackageOnly
```

该带开关的命令只选择两个 Mapper 测试类，普通单元测试需用上一条命令运行。工单数据库测试使用新建的数据，并在测试结束后回滚；账号查询测试只读取预置账号。

## 阶段复盘

请用自己的话说明：登录验证与权限校验的区别；工单编号、用户编号和更新行数的区别；为何方法名叫 closeTicket 仍必须调用 closeIfProcessing；为何 SQL 的 WHERE 需要包含旧状态和负责人。
