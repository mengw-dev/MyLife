# MyLife 使用指南

从仓库根目录开始。先启动数据库和后端，再启动前端。首次运行可以直接体验示例年鉴，不必注册，也不必手动导入 SQL。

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
