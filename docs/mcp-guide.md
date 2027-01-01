# 作业统计 MCP 助手 · Windows x64 v0.2.0

完整解压 ZIP 到固定目录，双击 **作业统计 MCP 助手.exe**。保留同目录的 Homework-MCP.exe、app 和 runtime，无需安装 Java。助手只用于设置和诊断，关闭后不影响客户端启动的网关。详细步骤见 [离线帮助](使用说明.html)。

## 客户端配置

完成下方数据连接后，到「MCP 接入」执行自检，再复制完整配置或单个服务对象。自检只验证本地网关，不代表第三方客户端已配置。按实际位置修改路径，服务名称 `homework`、传输方式 `stdio`，不要在 JSON 填密码或覆盖其他服务。

```json
{
  "mcpServers": {
    "homework": {
      "command": "C:\\Tools\\Homework-MCP\\Homework-MCP.exe",
      "args": ["serve"]
    }
  }
}
```

升级时先退出旧网关，解压到新目录。同一台电脑、同一 Windows 用户下，原有有效加密配置自动复用。若位置改变，请更新命令路径。新版仅支持真实快照，无需旧版配置脚本。无参数启动网关与 `serve` 相同，等待标准输入，不会打开助手。

## 接入自己的数据

1. 手机「设置 → WebDAV 配置」启用并测试 HTTPS 目录。每台发布手机独享一个目录，如 `https://dav.example.org/homework/`。普通自动备份可不开启。
2. 「设置 → MCP 数据服务」勾选班级，保留固定代号，点「开启并同步」。看到成功时间后再配置电脑。手机需有创建子目录、读写和删除权限，不支持重定向。
3. 助手「数据连接」输入 HTTPS 地址、用户名和应用密码。自动识别或补全 `/mcp/`，核对最终数据目录。建议使用仅可读取此目录的账号，应用密码本身不一定限制目录。点击「验证并保存」，只有在线校验成功才会保存。不要把密码发给 AI。
4. 「数据预览」中核对来源、时间、姓名授权和数量，展开班级查看最近五次作业。更新配置后，重启客户端的 MCP 进程。问：“查询服务状态并列出已授权班级，注明数据截至时间。”

在解压目录的 PowerShell 也可手动配置（命令行需填写含 `/mcp/` 的完整数据目录）：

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
- `webdav` 表示已发布快照，`cache` 表示离线缓存。回答时注明 `data_time`（UTC）；同一分析中 `revision` 改变时重新查询。Windows 当前用户 DPAPI 保护配置和缓存（用户目录 `.homework-mcp`），同一账号下的程序仍可能访问。离线只使用近 24 小时验证过的缓存。拒绝授权、撤销、校验失败不回退。
- 换账号、换目录或关闭 WebDAV **之前**，先在 MCP 页面停止同步并确认清理成功。断网时撤销不能立即到达云端，也无法收回已下载的副本。必要时手动删除旧 mcp/ 目录、废止应用密码并清理电脑缓存。

## 查询规则

先用 `get_service_status`、`list_classes`，再用 `list_students`、`list_assignments` 取 ID。班级和个人统计：`get_class_statistics`、`get_student_report`。按作业查询：`get_assignment_detail`、`get_assignment_statistics`、`get_grade_distribution`、`get_missing_students`、`get_unrecorded_students`、`get_pending_corrections`。

`from` / `to` 为作业日期（YYYY-MM-DD，含边界）。分页默认 50，最大 100。`rate` 是整数百分比，包含部分完成；未录入按 APP 默认值计入报表。`explicit_miss` 仅为明确未完成，`unrecorded` 不能当作未交。待订正含默认状态，请核对 `recorded`。
