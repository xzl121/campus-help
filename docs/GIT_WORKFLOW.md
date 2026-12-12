# Git 工作流

本文只记录本仓库适用的通用约定，不包含任何本机路径、凭据或密钥位置。

## 分支

- `main`：发布分支，远程为 `origin/main`。
- 功能开发建议开 `feature/<名称>` 分支，完成后合并回 `main`。

## 日常提交

```powershell
git status                  # 看哪些文件变了
git diff                    # 看具体改了什么
git add <文件路径>           # 只暂存确认过的文件
git commit -m "type(scope): 描述"
git push
```

## 提交信息约定

| 前缀 | 用途 |
| --- | --- |
| `feat` | 新增功能 |
| `fix` | 修复缺陷 |
| `refactor` | 不改变行为的重构 |
| `test` | 只改测试 |
| `docs` | 只改文档 |
| `chore` | 构建、依赖、忽略规则等杂项 |

标题用祈使句，正文说明「为什么改」，不要复述 diff。

## 忽略规则

`.gitignore` 已排除以下内容，不要临时用 `git add -f` 绕过：

- `.tools/`：工作区内的 Maven 发行版与本地仓库
- `**/target/`、`**/out/`：构建产物
- `**/.idea/`：IDE 配置
- `**/logs/`、`*.log`：运行日志
- `server/database-local.properties`：含真实数据库口令

## 首次推送

```powershell
git push -u origin main
```

之后同一分支直接 `git push`。

## 验证远程是否真的同步

配置了 `origin` 不等于代码已上传。比较两边提交编号：

```powershell
git rev-parse HEAD
git ls-remote origin refs/heads/main
```

两个值一致才代表远程分支已更新。

## SSH 连接

- 使用 `~/.ssh` 下的密钥，通过 `ssh.github.com:443` 连接（绕开 22 端口被限的情况）。
- **私钥与本机绝对路径不要写进仓库**，包括文档、注释、提交信息。
- 只把 `*.pub` 公钥内容登记到 GitHub 账号设置。

## 凭据

口令与 Token 一律不写入代码、不写入文档、不通过聊天传递；由本机凭据管理器保存。
