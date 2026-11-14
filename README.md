# MyLife

MyLife 是以人生时间线为首页的私人年鉴。你可以按年、月、日回顾生活、学习与重要事件，再通过「整理我的记录」编辑内容。日记改期时，预览会标出记录从哪一天移到哪一天。

## 在本机打开

### 先体验虚构年鉴

在前端目录运行以下命令。打开终端打印的地址，首页会引导未登录访客进入虚构年鉴，也可以直接访问 `/demo`。

```powershell
Set-Location frontend
npm install
npm run dev
```

### 登录并保存自己的记录

需要 Java 21 和 MySQL 8。准备一个专用数据库和有权使用该库的数据库账号。使用已经存在的开发库时，先确认数据库配置及迁移版本，保留备份。

后端终端（从项目根目录开始）：

```powershell
Set-Location backend
$env:DB_NAME = 'mylife'
$env:DB_USERNAME = Read-Host 'MySQL 用户名'
$env:DB_PASSWORD = Read-Host 'MySQL 密码' -MaskInput
.\mvnw.cmd spring-boot:run
```

后端监听本机的 8080 端口。前端默认通过本机开发代理请求后端。已有 MyLife 账号可以直接登录。首次在**本机开发环境**创建账号时，在启动后端前加上 `$env:MYLIFE_REGISTRATION_ENABLED = 'true'`，在启动前端前加上 `$env:VITE_ALLOW_REGISTRATION = 'true'`。创建后移除两个设置并重启，账号仍可使用。

日记、独立学习记录、重要事件和年度资料可从「整理我的记录」进入。导出文件包含这些文字对象，照片原文件需要通过运维备份单独保留。

## 项目入口

| 目录 | 内容 |
| --- | --- |
| [frontend](frontend/README.md) | Vue 3、TypeScript、Vite、Pinia、Element Plus |
| [backend](backend/README.md) | Java 21、Spring Boot、Session、MySQL 8、Flyway |
| [产品与开发文档](docs/mylife-docs/index.html) | 设计、接口、AI 改造任务书、首版验收 |
| [首版改造交付记录](docs/implementation/首版改造交付记录.md) | 本次变更、真实验证、运行与已知边界 |
| [S1连续时间线最新交付](docs/implementation/沉浸时间线与心路交付记录.md) | 连续镜头、模块边界、后端范围查询、42项后端测试及真实浏览器验证 |
| [时间线模块维护说明](frontend/src/modules/timeline/README.md) | 后续修改入口、职责、缓存/路由规则及纯数学测试 |

后端集成测试会清理业务表，使用单独的 MySQL 测试库。准备方法见 [后端测试](backend/README.md#测试)。前端运行 `npm run build` 检查类型并构建产物。

[MIT 许可证](LICENSE)
