# 作业统计 · Windows 本地 MCP 网关

第一阶段只读 WebDAV 快照，不能直连或修改手机。需要支持 stdio 的桌面 AI 客户端。请保留 EXE 旁的 app 和 runtime 目录，无需安装 Java。

## 先试演示班（无需账号）

解压到固定目录。在客户端添加本地 stdio 服务，或将 `homework` 项合并到现有配置。按实际位置修改路径，不要在 JSON 填密码。

```json
{
  "mcpServers": {
    "homework": {
      "command": "C:\\Tools\\Homework-MCP\\Homework-MCP.exe",
      "args": ["serve", "--demo"]
    }
  }
}
```

重新加载后试问：“列出授权班级，分别统计明确未完成和未录入人数，注明数据来源。”演示班 4 人，已完成、部分完成、明确未完成、未录入各 1 人，完成率 50%。`--demo` 不读真实数据。直接双击 EXE 会等待标准输入，不会显示聊天窗口。

## 接入自己的数据

1. 手机「设置 → WebDAV 配置」启用并测试 HTTPS 目录。每台发布手机独享一个目录，如 `https://dav.example.org/homework/`。普通自动备份可不开启。
2. 「设置 → MCP 数据服务」勾选班级，保留固定代号，点「开启并同步」。看到成功时间后再配置电脑。手机需有创建子目录、读写和删除权限，不支持重定向。
3. Windows 双击 `Configure.cmd`，依次输入 **mcp 子目录的 HTTPS 地址**（如 `https://dav.example.org/homework/mcp/`）、用户名和应用密码（不回显）。建议使用仅可读取此子目录的账号，应用密码本身不一定限制目录。程序校验快照成功才保存。不要把密码发给 AI。
4. 将 `args` 改成 `["serve"]`，重启客户端的 MCP 进程。问：“查询服务状态并列出已授权班级，注明数据截至时间。”

在解压目录的 PowerShell 也可运行配置：

```powershell
.\Homework-MCP.exe configure
```

检查当前连接（不输出名单）：

```powershell
.\Homework-MCP.exe status
```

停止所有网关进程后，删除本机凭据和缓存：

```powershell
.\Homework-MCP.exe clear
```

## 数据和权限边界

- 仅发布已选班级的班级名、作业标题、日期、完成和订正状态、评级、代号（或明确授权的姓名）、关联 ID 和默认状态。不发布学号、备注、评语及 WebDAV 配置。检查班级名和标题是否含姓名。代号不等于绝对匿名。访问同一目录的客户端共享授权范围。
- HTTPS 传输，云盘上是明文 JSON。外部 AI 客户端可能将查询结果发送给模型服务商，请确认有权处理这些数据。
- 每次查询检查 `manifest.json`，版本变化才下载 `snapshot-0.json` 或 `snapshot-1.json`，校验摘要和版本。停止录入约 30 秒后调度，两次自动同步至少相距 5 分钟。后台限制、网络中断可能推迟更新；可手动同步。快照上限 32 MiB。
- `webdav` 表示已发布快照，`cache` 表示离线缓存，`demo` 表示模拟数据。回答时注明 `data_time`（UTC）；同一分析中 `revision` 改变时重新查询。Windows 当前用户 DPAPI 保护配置和缓存（用户目录 `.homework-mcp`），同一账号下的程序仍可能访问。离线只使用近 24 小时验证过的缓存。拒绝授权、撤销、校验失败不回退。
- 换账号、换目录或关闭 WebDAV **之前**，先在 MCP 页面停止同步并确认清理成功。断网时撤销不能立即到达云端，也无法收回已下载的副本。必要时手动删除旧 mcp/ 目录、废止应用密码并清理电脑缓存。

## 查询规则

先用 `get_service_status`、`list_classes`，再用 `list_students`、`list_assignments` 取 ID。班级和个人统计：`get_class_statistics`、`get_student_report`。按作业查询：`get_assignment_detail`、`get_assignment_statistics`、`get_grade_distribution`、`get_missing_students`、`get_unrecorded_students`、`get_pending_corrections`。

`from` / `to` 为作业日期（YYYY-MM-DD，含边界）。分页默认 50，最大 100。`rate` 是整数百分比，包含部分完成；未录入按 APP 默认值计入报表。`explicit_miss` 仅为明确未完成，`unrecorded` 不能当作未交。待订正含默认状态，请核对 `recorded`。
