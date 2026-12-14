# MyLife · 私人年鉴

MyLife 把生活日记、学习记录和重要事件串成一条可以缩放的时间线，既能回顾一年，也能翻到某一天。

前端使用 Vue 3 和 TypeScript，后端使用 Java 21 和 Spring Boot 3。Flyway 管理 MySQL 数据库变更，GitHub Actions 自动构建前后端并运行测试。

**快速体验** · 在登录页展开「体验示例年鉴」，选定一个模板或让系统随机选择，再点击「开始体验」。

示例年鉴采用**写时复制（Copy-on-Write）**。访客共享同一份模板，首次修改某条记录时才创建该记录的私人副本，改动只对本次体验可见。

![MyLife 登录页与体验示例年鉴入口](docs/screenshots/login.png)

![按月份回顾这一年的时间线](docs/screenshots/timeline.png)

![记录库目录与日记阅读页](docs/screenshots/library.png)

![日记编辑与年鉴天气预览](docs/screenshots/diary.png)

<details>
<summary>本地运行、开发文档与部署</summary>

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

开发环境首次启动会准备「大学四年」体验年鉴。详见[体验配置](backend/README.md#启用体验账号)。

后端监听本机的 8080 端口。前端默认通过本机开发代理请求后端。已有 MyLife 账号可以直接登录。首次在**本机开发环境**创建账号时，在启动后端前加上 `$env:MYLIFE_REGISTRATION_ENABLED = 'true'`。创建后移除该设置并重启后端，账号仍可使用。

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

</details>

[项目 MIT 许可证](LICENSE) · [阅读版第三方字体与 OFL 许可](docs/mylife-docs/_shared/fonts/README.md)
