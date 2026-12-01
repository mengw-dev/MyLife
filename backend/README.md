# MyLife 后端

Java 21、Spring Boot 3、Spring Security、MyBatis-Plus、MySQL 8 与 Flyway。时间线从日汇总表查询统计和预览记录 ID，再从业务表读取摘要与详情。JSON 导出复用业务查询和字段映射。

启动参数和本机账号准备见 [项目首页](../README.md)。开发数据库账号通过 `DB_USERNAME` 和 `DB_PASSWORD` 注入。可用 `DB_HOST`、`DB_PORT` 和 `DB_NAME` 调整连接，开发 HTTP 默认绑定本机。

## 使用 Docker Compose 启动本机 MySQL

以下命令使用 PowerShell 7。在后端目录设置独立的 root 密码和应用密码，再启动 MySQL。

```powershell
$env:MYSQL_ROOT_PASSWORD = Read-Host 'MySQL 初始化管理员密码' -MaskInput
$env:MYSQL_PASSWORD = Read-Host 'MyLife 数据库账号密码' -MaskInput
docker compose up -d mysql
$env:DB_PORT = '3307'
$env:DB_USERNAME = 'mylife_app'
$env:DB_PASSWORD = $env:MYSQL_PASSWORD
.\mvnw.cmd spring-boot:run
```

MySQL 只监听宿主机回环地址。空数据卷会初始化 mylife 库和 mylife_app 账号。已有数据卷不会重新执行初始化。继续使用旧卷时，先用原管理员账号为 mylife 库创建应用账号并授权，再用该账号启动后端。

## 接口与存储

- [API 契约](../docs/02-API接口文档.md) 记录认证、时间线分页和导出字段。
- 私有记录、文件读取和导出都需要 Session。写操作携带 CSRF Token。媒体原图按归属读取并返回禁止缓存的响应。
- 媒体目录可通过 `MYLIFE_UPLOAD_DIR` 设置，默认位于进程工作目录下的 `uploads`。部署时将它放在私有路径。
- 上传上限为单张 10 MiB、2000 万像素，每账号 256 MiB。容量可通过 `MYLIFE_MEDIA_QUOTA_BYTES` 调整。实际支持 JPEG、PNG、GIF、WebP。
- Flyway V5 建立并回填时间线日汇总，V6 建立可重试的媒体清理任务，V14 加入恢复码。已有库升级前备份数据库和媒体并核对迁移历史。[部署手册](../deploy/README.md)

## 启用体验账号

本机开发环境默认开启体验并初始化「大学四年」。启动后端后，打开前端的 `/login`，选择该模板并点击「进入体验」。故事正文集中在 [college-life.json](src/main/resources/trial/college-life.json)。年度、月份与日记插图的日期可查阅 [插图清单](src/main/resources/trial/college-life-illustrations/manifest.json)。账号、记录、年度资料和时间线日汇总一次写入。后续重启只补录缺失的内置年度资料，保留已安装的记录和既有年度内容。

`MYLIFE_TRIAL_ENABLED=false` 关闭体验。`MYLIFE_TRIAL_COLLEGE_LIFE_ENABLED=false` 跳过初始化，已安装模板仍可体验。生产环境默认关闭体验和初始化，部署者可分别将两个变量设置为 `true` 来启用。

`application.yaml` 中的模板项配置在 `mylife.trial.templates` 下。内置的「大学四年」按 `t_user.trial_template_key = 'college-life'` 查找账号。初始化和验证见 [大学四年模板初始数据](../docs/implementation/2026-11-30-大学四年模板初始数据.md)。

本地调试也可以为程序员或教师模板指定已准备好的专用账号。将示例 ID 替换为实际 ID，再在启动后端的 PowerShell 设置：

```powershell
$env:MYLIFE_TRIAL_ENABLED = 'true'
$env:MYLIFE_TRIAL_PROGRAMMER_USER_ID = '10'
$env:MYLIFE_TRIAL_TEACHER_USER_ID = '11'
```

所有模板账号的 `trial_template_key` 都必须等于目录中的 `key`。省略 `user-id` 时按标识查找。正数额外限定账号 ID，0 隐藏该项。已有按 ID 配置的模板需要为确认可公开的专用账号补设标识。可用 `MYLIFE_TRIAL_IDLE_TIMEOUT` 调整空闲时限，默认 `30m`。

体验相关迁移为 V7 至 V13。升级时按目标环境的迁移历史核对版本顺序。V11 修订「大学四年」模板的文字。V12 为仍保留初始文本的模板日记补充与风景相符的细节，封面的选取规则见 [大学四年风景封面](../docs/implementation/2026-12-01-大学四年风景封面.md)。V13 增加模板相册和访客覆盖所需的字段及表。体验开启时，启动服务会为已安装的「大学四年」补录相册插图。关闭模板初始化仍允许已安装模板补录相册。实现入口见 [体验账号模块](../docs/implementation/2026-11-29-体验账号模块.md) 和 [大学四年体验相册](../docs/implementation/2026-12-01-大学四年体验相册.md)。

## 测试

使用仅供测试的 MySQL 实例或独立数据库和受限账号。数据库名须为 `mylife_test` 或 `mylife_test_*`，连接到本机。集成测试会清理该库的业务表，并使用每次运行独立的媒体目录。回滚测试会临时创建触发器。隔离实例启用二进制日志时，由管理员在该测试实例上设置 log_bin_trust_function_creators=ON。

```powershell
$env:MYLIFE_TEST_DB_URL = 'jdbc:mysql://127.0.0.1:3306/mylife_test_local'
$env:MYLIFE_TEST_DB_USERNAME = Read-Host '隔离测试库用户名'
$env:MYLIFE_TEST_DB_PASSWORD = Read-Host '隔离测试库密码' -MaskInput
.\mvnw.cmd verify
```

测试覆盖业务增改删查、认证、权限、时间线聚合和分页、照片引用竞争、上传回滚与导出。测试和恢复证据见 [交付记录](../docs/implementation/首版改造交付记录.md)。

## 运维备份

暂停应用写入后，备份同一时点的 MySQL 数据库和整个私有媒体目录。恢复演练要使用新库和新目录，逐表比对记录和关系，再比对媒体文件数量与 SHA-256。启动恢复副本后，验证私人照片仍能通过会话读取。文字 JSON 和含原图的个人 ZIP 用于带走记录，实例恢复依赖数据库及媒体备份。[部署和恢复手册](../deploy/README.md)

## 认证与账号模块目录

`src/main/java/cn/mengw21/mylife/module/auth` 按请求入口、账号操作和会话职责组织：

- `controller/AuthController` 接收注册、登录、登出和当前用户请求，调用 `service/AuthService`。
- `controller/AccountController` 接收改昵称、改密码和注销请求，调用 `service/account/AccountService`。改密的 HTTP 路径是 `PUT /api/v1/auth/password`。
- `service/LoginSessionService` 建立和结束登录会话。改密和注销使用提交后结束会话的入口。
- `service/AccountWriteLock` 管理账号行锁，`service/BcryptPasswordPolicy` 提供普通注册、登录和改密共用的 BCrypt 字节数规则。
- `service/account/UserCleanupService` 按外键依赖清理用户的业务数据。账号行由发起注销的服务删除，媒体文件在提交后清理。
- 体验账号创建代码位于同级的 `module/trial/service`。

现行 HTTP 契约见 [API 接口文档](../docs/02-API接口文档.md)。本次职责调整与验证见 [认证包职责整理](../docs/implementation/2026-11-29-认证包职责整理.md)。

## 时间线模块目录

`src/main/java/cn/mengw21/mylife/module/timeline` 与其他业务模块按职责分包：

```text
timeline/
├── controller/       时间线与搜索接口
├── service/          查询及日汇总维护接口
│   └── impl/         业务实现与事务边界
├── mapper/           MyBatis 查询与汇总写入接口
├── entity/           日汇总表的完整数据实体
├── vo/               独立的年、月、日及分页响应对象
├── enums/            记录类型枚举
└── util/             预览摘要规范化
```

SQL 继续位于 `src/main/resources/mapper/timeline`，其 namespace、结果类型和跨文件 SQL 引用与 Java 包名同步。`entity/TimelineDailySummary` 承载汇总表的一行完整数据，Service 组装实体后交给 Mapper 写入；Mapper 内的 `DailySummary` record 只承接重算得到的数量和预览 ID。组合主键继续由自定义 SQL 处理，实体不继承含独立 ID 和审计时间的 `BaseEntity`。GET 接口沿用路径及查询参数，当前不额外建立请求 DTO。目录重构保持接口 JSON 字段、空值规则、摘要规范化、预览顺序和事务行为。

### 时间线响应对象关系

以下类位于 `src/main/java/cn/mengw21/mylife/module/timeline/vo`，按年、月、日和共用结构组织：

```text
vo/
├── year/
│   ├── TimelineYearOverviewVO.java
│   └── TimelineYearDetailVO.java
├── month/
│   ├── TimelineMonthOverviewVO.java
│   └── TimelineMonthDetailVO.java
├── day/
│   ├── TimelineDayOverviewVO.java
│   ├── TimelineDayDetailVO.java
│   └── TimelineDayPaginationVO.java
├── shared/
│   ├── TimelineCountsVO.java
│   ├── TimelineEntrySummaryVO.java
│   └── TimelinePaginationVO.java
├── TimelineBoundsVO.java
└── TimelineLibraryItemVO.java
```

`year`、`month`、`day` 放对应时间层级的响应对象；`shared` 只放多个层级共用的响应结构，不放独立接口响应。导航边界和记录库条目各有明确用途，保留在 `vo` 根包。日期专用分页属于 `day`，其中复用的通用分页属于 `shared`。

Controller、Service、Mapper 等包按技术职责组织，当前文件数量少，不继续按时间层级细分。共用 VO 限于时间线模块，不移动到项目级 `common`。

| 查询动作 | 返回类型 | 内容 |
| --- | --- | --- |
| 查看年份列表 | `List<TimelineYearOverviewVO>` | 每项是一个年份的概况：年度资料、数量和预览 |
| 展开某一年 | `TimelineYearDetailVO` | `months` 中每项为 `TimelineMonthOverviewVO`，另含重要事件当前页及其分页 |
| 展开某月 | `TimelineMonthDetailVO` | 包含 `year`、`month`，以及有记录日期的 `days: List<TimelineDayOverviewVO>` |
| 查看某天 | `TimelineDayDetailVO` | 日记、学习记录、事件三组 `TimelineEntrySummaryVO` 列表，以及数量和各组分页 |

`months` 固定包含 12 个月；月概况不嵌入日期集合，展开月份后由月份详情的 `days` 提供日期概况，空月保留年月且 `days=[]`。日期概况不嵌入记录列表，打开日期时另行请求日期详情。`TimelineEntrySummaryVO` 用于预览和列表，完整正文由业务模块的详情接口提供。

年、月、日节点统一使用 `Overview`，展开后使用 `Detail`。月份图文继续来自 `TimelineMonthOverviewVO.preview`，不增加月份资料表。此次接口变更的原因、兼容性和验证记录见 [月份详情统一记录](../docs/implementation/2026-11-27-时间线月份详情统一记录.md)；长期规范见开发规范 §4.5 与 §13.1。

`TimelineCountsVO` 仅包含三类数量；`TimelineDayPaginationVO` 包含三组 `TimelinePaginationVO`。`TimelineBoundsVO` 提供导航日期边界，`TimelineLibraryItemVO` 用于记录库和搜索结果。
