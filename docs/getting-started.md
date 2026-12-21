# MyLife 使用指南

## Windows 一键体验

下载源码 ZIP 后请先完整解压，或使用 Git 克隆。双击根目录的 [启动MyLife.bat](../启动MyLife.bat)，等浏览器自动打开。建议预留数 GB 空间，并使用较短的本机路径。首次启动会初始化示例年鉴，无需注册或手动导入 SQL。

| 在哪里启动 | 会发生什么 |
| --- | --- |
| 源码目录，已安装 Docker Desktop | 首次默认启动本机 Linux 容器引擎，构建当前源码。下次启动复用构建缓存和数据卷。 |
| 源码目录，尚未安装 Docker | 输入 `1` 后才会调用 winget 安装 Docker Desktop。缺少 winget 时会打开官方安装页。按系统提示完成设置，如需重启，重启后再次双击启动。输入 `2` 可直接使用免安装版，输入 `0` 退出。 |
| 免安装包目录 | 直接使用随包提供的 Java 21、MySQL 8.4 和预编译网页。无需 Docker、Node.js 或开发工具。 |

**停止与切换**　关闭浏览器不会结束服务。请先双击 [停止MyLife.bat](../停止MyLife.bat)，再从源码目录双击 [选择启动方式.bat](../选择启动方式.bat)。启动器按 Windows 用户记住上一次成功选择。源码目录的停止脚本会停止该用户的两种体验服务，独立 ZIP 的停止脚本仅停止免安装版。它们不会关闭 Docker Desktop 或系统已有的 MySQL。

**版本与下载**　源码方式会构建当前代码。选项 `2` 在 Git 检出稳定版标签时使用对应的发布包，按版本分别缓存。未检出标签时优先使用已有缓存，首次从[官方发布页](https://github.com/mengw-dev/MyLife/releases)下载最新稳定版的 `MyLife-Windows-x64.zip`，核对 GitHub 提供的 SHA-256 后解压，之后复用本机缓存。没有正式发布、网络受限或校验失败时不会运行下载文件。也可手动下载该 ZIP 和同名 `.sha256`，用 `Get-FileHash .\MyLife-Windows-x64.zip` 核对后完整解压。GitHub 自动生成的 Source code ZIP 只有源码。升级前先停止并备份，使用新版独立包时请避免再从旧缓存启动。

**本机数据**　网页仅监听本机，默认打开 `http://127.0.0.1:8088/login`。端口被占用时使用窗口显示的新地址。两种方式分别保存数据，切换不会自动迁移。体验账号的变更只在临时会话里可见。需要长期保存时请参阅下文的个人账号配置。

- Docker 版使用专用的 Compose 项目和两个持久卷，项目名及随机密码保存在 `%LOCALAPPDATA%\MyLife\QuickStart\docker.json`。不要删除该文件或数据卷。
- 免安装版的数据库、照片、密码和日志位于 `%LOCALAPPDATA%\MyLife\QuickStart\portable`。请勿分享整个目录，备份前先正常停止。运行包缓存位于相邻的 `package` 目录。
- Docker 无法启动时请检查 Docker Desktop 的 Linux 容器与虚拟化设置。免安装版启动失败时查看 `app.log` 和 `mysql.log`，确认已完整解压并具备 Microsoft VC++ x64 运行库。若路径包含系统代码页无法表示的字符，启动器会尝试 NTFS 短路径和临时目录联接。若磁盘不支持短路径，请解压到较短的英文目录。两种方式都只用于本机体验。

**构建与发布**　[Windows 发布工作流](../.github/workflows/windows-release.yml)支持手动运行，生成经过解压、登录、停止与重启测试的 Actions 构件。推送如 `v1.0.0` 的版本标签时，验证通过后自动创建 Release，附上免安装 ZIP、校验文件和运行环境源码。带连字符的标签作为预发布，不供启动器默认下载。手动运行工作流不会创建公开发布。

## 手动开发环境

以下步骤适合需要调试源码的用户，也适用于 macOS 和 Linux。先启动数据库和后端，再启动前端。

## 1. 准备环境

- **JDK 21**：用 `java -version` 检查。仓库提供 Maven Wrapper，首次运行需要联网下载 Maven 和依赖。
- **Node.js 22 和 npm**：用 `node -v`、`npm -v` 检查。这也是项目 CI 使用的 Node.js 主版本。
- **MySQL 8**：已有专用数据库可以直接使用。没有的话，安装 Docker 和 Compose，用下方的本地配置启动 MySQL。普通单机开发不用 Redis。

以下命令使用 PowerShell 7。macOS 和 Linux 的 Bash 命令见下方折叠区。请在新终端中操作，避免沿用生产环境的数据库或运行配置。

## 2. 启动后端

在第一个终端进入 `backend`，**任选一种**数据库配置。默认的 `dev` 环境只在本机监听。启动时 Flyway 会自动更新表结构，因此请使用独立的开发库；如有旧数据，先备份数据库及媒体目录。

### 方式 A：用 Docker 启动本地 MySQL

```powershell
cd backend
$env:MYSQL_ROOT_PASSWORD = Read-Host 'MySQL 初始化管理员密码' -MaskInput
$env:MYSQL_PASSWORD = Read-Host 'MyLife 应用账号密码' -MaskInput
docker compose up -d --wait mysql
$env:DB_PORT = '3307'
$env:DB_USERNAME = 'mylife_app'
$env:DB_PASSWORD = $env:MYSQL_PASSWORD
.\mvnw.cmd spring-boot:run
```

[本地 Compose 配置](../backend/docker-compose.yml)在空卷中创建 `mylife` 库和 `mylife_app` 账号，并将数据库映射到本机的 **3307** 端口。请妥善保存两组密码；复用旧卷时，请输入原来的密码，修改环境变量不会重置已有账号。

### 方式 B：使用已有的 MySQL

请先准备一个空的 `mylife` 数据库和仅对该库有建表、变更结构及读写权限的专用账号。按实际情况修改地址、端口和库名。

```powershell
cd backend
$env:DB_HOST = '127.0.0.1'
$env:DB_PORT = '3306'
$env:DB_NAME = 'mylife'
$env:DB_USERNAME = Read-Host 'MySQL 用户名'
$env:DB_PASSWORD = Read-Host 'MySQL 密码' -MaskInput
.\mvnw.cmd spring-boot:run
```

<details>
<summary>macOS / Linux：使用 Bash 启动后端</summary>

在仓库根目录执行。以下使用 Docker；若已有本地 MySQL，跳过 Docker 的四行配置与启动命令，改用实际的 `DB_PORT`、`DB_USERNAME` 和 `DB_PASSWORD`。库名默认是 `mylife`。

```bash
cd backend
read -rsp 'MySQL root password: ' MYSQL_ROOT_PASSWORD; echo
read -rsp 'MyLife database password: ' MYSQL_PASSWORD; echo
export MYSQL_ROOT_PASSWORD MYSQL_PASSWORD
docker compose up -d --wait mysql
export DB_PORT=3307 DB_USERNAME=mylife_app DB_PASSWORD="$MYSQL_PASSWORD"
bash ./mvnw spring-boot:run
```

</details>

首次启动会准备示例年鉴。等后端启动完成，再打开 [本机体验模板列表](http://127.0.0.1:8080/api/v1/trial/templates)。默认配置下应能看到包含「大学四年」的 JSON 响应。保留这个终端。

## 3. 启动前端

在仓库根目录另开一个终端，执行：

```sh
cd frontend
npm ci
npm run dev
```

打开终端输出的地址，通常为 [http://localhost:5173](http://localhost:5173)。登录页由前端提供，`/api` 请求由 Vite 代理到 `127.0.0.1:8080`。只打开前端能看到登录页，但无法使用真实账号或体验模板。

## 4. 第一次使用

1. 在登录页展开「体验示例年鉴」，选择「大学四年」或随机模板，点击「开始体验」。体验改动只在当前临时会话中可见，不会修改原模板。请勿在体验账号中保存需要长期保留的内容。
2. **年鉴**：用滚轮缩放、左右拖动或点击节点，从年份走到某一天。想看指定日期，可打开「浏览选项」。
3. **记录库**：点击「我的记录」旁的日历，选择日期，直接跳到对应记录。当天没有记录时可跳转到前后最近的日期。定位后还能继续翻读相邻记录。
4. **搜索**：输入关键词，或按日期浏览。用「日期与阶段」限制范围，再切换日记、笔记、学习、事件或照片。只填开始或结束日期也可以。
5. **写一篇自己的日记**：如果要保留内容，请先使用正式账号登录。进入记录库，点击「写日记」，保存后可从相应日期找到它。

### 本机创建个人账号

默认关闭注册。若还没有账号，在第一个终端按 `Ctrl+C` 停止后端，保留数据库变量，执行：

```powershell
$env:MYLIFE_REGISTRATION_ENABLED = 'true'
.\mvnw.cmd spring-boot:run
```

重新打开登录页，完成注册并妥善保管恢复码。随后再次停止后端，运行以下命令关闭注册；已创建的账号仍可登录。

```powershell
Remove-Item Env:MYLIFE_REGISTRATION_ENABLED
.\mvnw.cmd spring-boot:run
```

使用 Bash 时，可只为本次启动运行 `MYLIFE_REGISTRATION_ENABLED=true bash ./mvnw spring-boot:run`。完成注册后停止并按原命令重启。

## 5. 停止、重启和备份

- 两个终端分别按 `Ctrl+C`。使用方式 A 时，在后端终端执行 `docker compose stop mysql`，数据卷会保留。下次运行可重复方式 A，密码保持不变。
- 前端依赖没有变化时，第二次启动可直接在 `frontend` 执行 `npm run dev`。新终端需要重新设置后端数据库变量。
- 个人资料可以从头像菜单导出。要恢复整个实例，需在暂停写入后同时备份数据库和媒体目录；按本文启动时媒体默认在 `backend/uploads`。个人 ZIP 不能代替整站备份。
- 本文仅用于本机开发。对外开放前请使用[部署手册](../deploy/README.md)，核对 HTTPS、注册策略、数据卷和备份。

## 6. 常见问题

| 现象 | 检查方法 |
| --- | --- |
| 后端无法连接数据库 | 方式 A 在 `backend` 执行 `docker compose ps`，确认 MySQL 已就绪并使用 3307；方式 B 核对实际端口、库名与账号权限。 |
| 已有数据卷报密码错误 | 使用初始化时的应用密码。不要为重设密码而删除数据卷。 |
| 能看到登录页，点击体验却失败 | 先检查后端启动日志和模板列表。若手动改过后端端口，在启动前端前设置 `MYLIFE_DEV_API_TARGET`，例如 `http://127.0.0.1:8081`。 |
| 没有体验模板 | 确认正在使用开发环境，且未关闭体验或首次初始化。详见[体验配置](../backend/README.md#启用体验账号)。 |
| 找不到注册入口 | 确认注册开关是在启动后端的同一个终端中设置的，并在重启后刷新登录页。 |

## 开发与维护

- [前端说明](../frontend/README.md) · [时间线维护说明](../frontend/src/modules/timeline/README.md) · [后端说明](../backend/README.md)
- [API 契约](02-API接口文档.md) · [数据库设计](03-数据库设计文档.md) · [数据库迁移](../backend/src/main/resources/db/migration)
- [单机部署与恢复](../deploy/README.md) · [双实例部署与验收](../deploy/CLUSTER.md) · [持续集成](../.github/workflows/ci.yml)

前端在 `frontend` 执行 `npm ci`、`npm run lint`、`npm test` 和 `npm run build`。在 Git 工作副本中还可执行 `npm run check:docs` 检查仓库内的文档链接、图片和 JSON 示例。后端集成测试会清理测试库，必须先按[测试库配置](../backend/README.md#测试)准备隔离数据库，切勿使用个人数据所在的库。

[返回项目首页](../README.md)
