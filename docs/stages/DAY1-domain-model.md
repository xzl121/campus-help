# 第一天：工单对象与状态规则

这是教学骨架，构造方法和业务方法由学习者逐步完成。

## 当天目标

1. 完成构造方法，理解参数、字段、this 和初始状态。
2. 实现接单、开始处理、关闭；非法操作不得修改对象。
3. 编写并实际运行正常流程与异常流程的测试。

## 任务一：实现 Ticket 构造方法

文件：src/campushelp/Ticket.java。

构造方法已实现。以下要求保留作为复习和验收依据：

- title 为 null、空字符串或纯空白时，抛出 IllegalArgumentException。
- 原始 title 长度超过 50 时，抛出 IllegalArgumentException。
- 将 id、description、location、studentId 参数保存到对应字段。
- 标题先按原始字符串检查长度，再 trim() 保存。
- status 设置为 TicketStatus.PENDING。
- assigneeId 初始为 null。
- createdAt 使用 LocalDateTime.now()。
- id 允许为 null，为后续数据库生成编号预留空间。

本练习暂时不添加任意修改状态的 setter。其他字段的完整输入校验在接口阶段继续完成。

## 运行

在项目根目录 D:\Help_me_find_work 的 PowerShell 中执行：

```powershell
.\java-basics\run.ps1
```

也可以在 IDE 中将 java-basics/src 标记为源码目录，再运行 campushelp.Main。

运行 Main 可以观察正常工单的初始字段。

## 第一个检查点

- 标题显示为 [宿舍断网]，没有首尾空格。
- 提交人为 1001。
- 状态为 PENDING。
- 负责人为空。
- 创建时间非空。
- 编号为空，因为当前没有连接数据库。

Main 的打印结果用于初步观察，不代替后续自动化断言测试。

完成后提交：构造方法代码、运行输出、对 this.title = title.trim() 的解释。

## 构造方法的边界检查

运行不依赖外部测试库的自动化检查：

```powershell
.\java-basics\run.ps1 -MainClass campushelp.TicketCreationChecks
```

检查 null、空字符串、纯空格、51 字符被拒绝，50 字符被接受；同时检查标题去空格、初始状态、初始负责人和创建时间。共 9 项，全部通过时输出 `All 9 creation checks passed.`。

这些检查只覆盖构造方法；业务方法及数据库事务需要分别验证。

## 接单方法检查

实现 accept(Long workerId) 后运行：

```powershell
.\java-basics\run.ps1 -MainClass campushelp.TicketAcceptChecks
```

共 8 个场景：正常编号、最小合法编号、最大合法编号，null/0/负数非法编号，以及同人重复接单和他人重复接单。失败场景同时验证状态和负责人保持不变。

这是对内存对象的顺序调用检查；数据库并发接单和事务回滚另行验证。

## 第一天完整代码验收

```powershell
.\java-basics\run.ps1 -MainClass campushelp.Day1Checks
```

执行 9 个构造场景、8 个接单场景、2 个处理权限场景、13 个完整流程及状态边界场景。全部通过时输出 `Day 1: all 32 scenarios passed.`。

关闭状态的枚举名为 CLOSED。关闭后保留负责人；提前关闭、他人关闭、重复关闭均应失败且不得修改原数据。

当前检查程序由助手补充，业务方法主要由学习者编写。通过代码验收后，还需要学习者独立解释校验顺序、Long 值比较和状态流转，才能完成当天学习验收。
