# MyLife

MyLife 是以人生时间线为首页的私人年鉴。你可以按年、月、日回顾生活、学习与重要事件，再到「记录库」查找和编辑内容。日记改期时，预览会标出记录从哪一天移到哪一天。

## 在本机打开

### 启动前端

从项目根目录运行以下命令，打开终端打印的地址。未登录时会进入登录页。

```powershell
Set-Location frontend
npm ci
npm run dev
```

### 体验大学四年或登录自己的账号

需要 Java 21 和 MySQL 8。准备一个专用数据库和有权使用该库的数据库账号。使用已经存在的开发库时，先确认数据库配置及迁移版本，保留备份。

保持前端终端运行，在项目根目录另开一个 PowerShell 7 终端启动后端。

```powershell
Set-Location backend
$env:DB_NAME = 'mylife'
$env:DB_USERNAME = Read-Host 'MySQL 用户名'
$env:DB_PASSWORD = Read-Host 'MySQL 密码' -MaskInput
.\mvnw.cmd spring-boot:run
```

开发环境首次启动会准备「大学四年」体验年鉴。在登录页选择「一名普通计算机专业学生的大学四年」或「随机选择」，再点「开始体验」，即可浏览 2022 年 9 月至 2026 年 6 月的日记、学习记录和重要事件。[体验配置](backend/README.md#启用体验账号)

后端监听本机的 8080 端口。前端默认通过本机开发代理请求后端。已有 MyLife 账号可以直接登录。首次在**本机开发环境**创建账号时，在启动后端前加上 `$env:MYLIFE_REGISTRATION_ENABLED = 'true'`。创建后移除该设置并重启后端，账号仍可使用。

从「记录库」进入记录目录，或在「回顾」切换月度与年度。月度回顾支持标题、正文和可选封面。目录的「整理选项」可进入全局搜索、日记高级筛选、学习记录、重要事件、人生阶段和相册。搜索可按日期和人生阶段缩小范围，年鉴可在「浏览选项」按阶段浏览。相册支持添加或修改拍摄日期。

右上角头像菜单可按日期和知识分类导出 JSON 或 Markdown，也可下载包含照片原件与关联的个人 ZIP。可在账号设置生成一次性密码恢复码，或调整本设备的正文字号与年鉴打开位置。

## 项目入口

| 目录 | 内容 |
| --- | --- |
| [frontend](frontend/README.md) | Vue 3、TypeScript、Vite、Pinia、Element Plus |
| [backend](backend/README.md) | Java 21、Spring Boot、Session、MySQL 8、Flyway |
| [产品与开发文档](docs/mylife-docs/index.html) | 现行接口、数据库、验收路径和历史设计 |
| [首版改造交付记录](docs/implementation/首版改造交付记录.md) | 首版历史证据，不能代替现版验收 |
| [连续时间线阶段交付](docs/implementation/沉浸时间线与心路交付记录.md) | 该阶段的连续镜头、模块边界、范围查询与验证记录 |
| [记录关联筛选与照片导出](docs/implementation/2026-12-01-记录关联筛选与照片导出.md) | 阶段筛选、拍摄日期、缩略图和按范围导出的变更与验证 |
| [月度回顾与阅读偏好](docs/implementation/2026-12-01-月度回顾与阅读偏好.md) | 月度正文与封面、回顾入口和本机阅读偏好 |
| [时间线模块维护说明](frontend/src/modules/timeline/README.md) | 后续修改入口、职责、缓存/路由规则及纯数学测试 |

## 质量检查

- 后端在 `backend` 运行 `mvnw verify`，检查 Java 基础格式、打包并运行 MySQL 集成测试。[测试库配置](backend/README.md#测试)
- 前端在 `frontend` 运行 `npm ci`、`npm run lint`、`npm test` 和 `npm run build`。`lint` 检查 Vue 单文件组件解析和行尾空白，`npm run format` 仅修整行尾空白。
- 文档在 `docs/scripts` 运行 `npm ci`。修改 Markdown 后运行 `npm run build` 更新 HTML，再运行 `npm run check` 核对内容和链接。
- GitHub Actions 在 PR 和 `main` 更新时运行上述检查。[CI 配置](.github/workflows/ci.yml)

## Linux 云服务器部署

域名与 HTTPS、版本升级、数据库和照片备份、隔离恢复和监测见 [部署手册](deploy/README.md)。

[项目 MIT 许可证](LICENSE) · [阅读版第三方字体与 OFL 许可](docs/mylife-docs/_shared/fonts/README.md)
