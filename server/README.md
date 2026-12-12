# server — CampusHelp 服务端

Spring Boot + MyBatis + MySQL 主工程。DAY2 之后的所有阶段代码都在这里，
`DAY3` 起不再新建目录，因为它们是同一个工程的迭代。

```powershell
.\server\run.ps1                              # 启动（需先配 database-local.properties）
.\server\run.ps1 -PackageOnly                 # 只构建，跳过数据库测试
.\server\run.ps1 -CheckPaging -PackageOnly    # 分页专项
.\server\run.ps1 -CheckLogs -PackageOnly      # 事务与并发接单
.\server\run.ps1 -CheckTimeline -PackageOnly  # 时间线
```

完整的构建、建库与验收说明见根目录 [README](../README.md)；
按阶段的学习文档见 [docs/stages](../docs/stages/)。
