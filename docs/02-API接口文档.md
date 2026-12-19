# MyLife API 接口文档

| 项目 | 内容 |
| --- | --- |
| 文档版本 | V1.3目标补充（2026-11-11）；§16心路待实施，§11.7沿用已实施代表摘要 |
| 接口前缀 | /api/v1 |
| 接口风格 | RESTful |
| 数据格式 | JSON |

> 当前后端提供账号认证、人生阶段、日记、学习记录、重要事件、知识分类与笔记、媒体、年度与月度资料、时间线、搜索和 JSON / Markdown 导出。后续章节另行标明尚未交付的接口。内置「大学四年」通过临时体验会话访问。

## 目录

- [1. 全局约定](#1-全局约定)
- [2. 用户认证接口](#2-用户认证接口)
- [3. 人生阶段接口](#3-人生阶段接口)
- [4. 日记接口](#4-日记接口)
- [5. 知识分类接口](#5-知识分类接口)
- [6. 知识笔记接口](#6-知识笔记接口)
- [7. 学习记录接口](#7-学习记录接口)
- [8. 重要事件接口](#8-重要事件接口)
- [9. 照片接口](#9-照片接口)
- [10. 年度资料接口](#10-年度资料接口)
- [11. 时间线接口（首版核心）](#11-时间线接口首版核心)
- [12. 搜索接口](#12-搜索接口)
- [13. 数据导出与备份](#13-数据导出与备份)
- [14. API 统一开发要求](#14-api-统一开发要求)
- [15. V1.1 契约修订与实施边界](#15-v11-契约修订与实施边界)
- [16. V1.3 年度心路接口（待实施）](#16-v13-年度心路接口待实施)

## 1. 全局约定

### 1.1 基础信息

- Base URL: `/api/v1`
- Content-Type: `application/json`
- Authentication: Session

所有需要登录的接口通过 Session Cookie 认证。无需预先登录的入口包括 `GET /auth/registration`、`GET /auth/csrf`、`GET /trial/templates`，以及 `POST /auth/login`、`POST /auth/register`、`POST /auth/password/reset` 和 `POST /trial/session`。匿名写入仍需 CSRF。已弃用的教学入口 `/health/me` 仅在开发或测试环境提供；读取账号用 `GET /auth/me`，运维存活检查使用 `/actuator/health`（不带业务 API 前缀）。

不使用 JWT。

### 1.2 用户身份

所有业务接口禁止接收 `userId` 作为数据权限依据。

服务端从 Spring Security 获取当前登录用户 ID。已登录页面可在请求头 `X-MyLife-User-Id` 中携带当前页面的用户 ID（十进制字符串）。若它与当前会话不一致，返回 HTTP 409、业务码 `40909`；客户端应停止旧账号请求并重新确认身份，不应自动重放。该头只作一致性检查，不授予任何权限；省略时沿用原会话校验。

### 1.3 ID 格式

数据库主键使用 `BIGINT`。

JSON 中统一使用字符串传递 ID，避免 JavaScript 数字精度问题。

例如：

```json
{
  "id": "10001"
}
```

### 1.4 日期格式

业务日期：

```text
2026-11-06
```

时间戳：

```text
2026-11-06T10:30:00Z
```

业务日期使用 `LocalDate`，时间戳使用 UTC。前端按 `Asia/Shanghai` 判断今天与当前年份、展示上传和更新时间等时刻；笔记搜索及照片无拍摄日时按 §12 的入库口径筛选。日期格式为有效 YYYY-MM-DD，年份 1000—9999；不要把业务日期转 UTC 后截断。from/to 均含边界且 from ≤ to，允许分别省略。未来日期允许保存但前端须标注未来，不代表已经发生；不提供计划状态。

### 1.5 统一响应格式

成功：

```json
{
  "code": 0,
  "message": "success",
  "data": {}
}
```

分页：

```json
{
  "code": 0,
  "message": "success",
  "data": {
    "records": [],
    "page": 1,
    "pageSize": 20,
    "total": 0,
    "pages": 0
  }
}
```

失败：

```json
{
  "code": 40001,
  "message": "参数校验失败",
  "data": {
    "fieldErrors": [
      {
        "field": "recordDate",
        "message": "记录日期不能为空"
      }
    ]
  }
}
```

### 1.6 HTTP 状态码

| 状态码 | 含义 |
| --- | --- |
| 200 | 请求成功；现有删除接口返回统一 JSON，data 为 null |
| 201 | 创建成功 |
| 204 | 无响应体的成功；仅端点明确采用时使用，不包装 JSON |
| 400 | 参数错误。缺少必填查询参数时使用业务码 40001，并在 `data.fieldErrors` 中返回参数名 |
| 401 | 未登录 |
| 403 | 无权操作或 CSRF 校验失败 |
| 404 | 资源不存在或不属于当前用户 |
| 405 | 请求方法不受支持。业务码 40501，`Allow` 响应头列出支持的方法 |
| 409 | 业务冲突 |
| 413 | 文件过大 |
| 415 | 文件类型不支持 |
| 500 | 服务端异常 |

### 1.7 请求与分页通则

分页 page 默认 1、pageSize 默认 20，范围分别 ≥1、1—100；不合法返回 400。PUT 完整替换可编辑字段，必填字段不能省略；可空关联必须显式传 null 清空，数组传 [] 清空，不能靠省略保留旧值。ID 只能引用当前用户资源。创建三类记录返回 201 + data:{id}，更新/删除成功返回 200 + data:null；详情返回业务 VO。

首版标题上限 200（学习标题可空），年度标题 120，年度简介 10000。正文、事件描述、学习理解和问题各最多 100000 字符。日记、事件和知识笔记的多图附件上限为 50 张；单张封面不适用。字段超限返回 400，不允许静默截断。所有个人资源跨用户返回 404。

## 2. 用户认证接口

| 方法 | 接口 | 功能 |
| --- | --- | --- |
| GET | /auth/csrf | 获取 CSRF Token |
| GET | /auth/registration | 查询注册是否开放 |
| POST | /auth/register | 用户注册 |
| POST | /auth/login | 用户登录 |
| POST | /auth/logout | 用户登出 |
| GET | /auth/me | 获取当前用户 |
| GET | /trial/templates | 查询体验开放状态与模板 |
| POST | /trial/session | 开始体验并建立临时会话 |
| GET | /trial/illustrations/{id} | 读取当前内置体验模板的插图 |
| PUT | /auth/password | 修改密码 |
| POST | /account/recovery-code | 验证当前密码并生成一次性恢复码 |
| POST | /auth/password/reset | 使用恢复码重设密码 |
| PUT | /account/nickname | 修改本人昵称 |
| DELETE | /account | 校验当前密码并注销账号 |

注册请求：旧客户端可附带已弃用的可选字段 `email`，仍校验格式；新注册不再写入邮箱，已有账号的历史数据不因此被改写。

```json
{
  "username": "testuser",
  "password": "12345678",
  "nickname": "测试用户",
  "inviteCode": "由站点维护者提供的邀请码"
}
```

登录请求：

```json
{
  "username": "testuser",
  "password": "12345678"
}
```

当前用户响应：

```json
{
  "id": "1",
  "username": "testuser",
  "nickname": "测试用户",
  "createdAt": "2026-11-06T10:00:00Z"
}
```

### 2.1 认证行为

GET /auth/csrf 匿名返回统一响应 data:{token}；写请求含注册/登录携带 X-XSRF-TOKEN。Session Cookie 为 HttpOnly，XSRF-TOKEN 是另一个前端可读 Cookie。生产 Session 使用 Secure 与适当 SameSite。

注册状态可匿名查询，统一响应 `data:{enabled,inviteRequired}`。注册默认关闭，由 `MYLIFE_REGISTRATION_ENABLED` 控制。生产开启注册还需要配置 24–128 字符的邀请码，客户端提交 `inviteCode`。关闭时注册返回 40303，邀请码无效返回 40301。本机开发可只开启注册开关。注册、修改密码和重设密码接受 8–64 个字符，UTF-8 编码最多 72 字节。

注册 201 + UserVO，不自动登录；登录 200 + UserVO 并建立 Session；登出 200 + data:null。登录/登出后重新获取 CSRF；401 清理认证、私人缓存及旧请求再跳登录。403 的 CSRF 失败采用 code=40302；其他拒绝为 40301。

登录与注册使用相同的用户名格式，允许 4 至 20 位字母、数字或下划线。注册时昵称可选，空白昵称按 `null` 保存。登录成功后尝试刷新最后登录时间，写入失败时仍返回已建立的会话。会话查询暂时失败时，页面保留原地址并允许重试。

修改密码 `PUT /auth/password` 请求 `{oldPassword,newPassword}`。成功后清除原恢复码，数据库提交后使既有会话失效。

注销账号 `DELETE /account` 必须发送 JSON 请求体 `{"password":"当前密码"}`。缺少密码或校验失败返回 400；体验账号和模板账号不能自行注销。校验成功后清理用户数据、恢复码和会话。注销和体验账号过期清理都在删除账号的事务内登记待清理的原图，提交后由后台任务异步处理，失败可重试。

首版采用受控注册/测试账号；关闭注册时 POST /auth/register 返回 403、code=40303，界面不提供无效注册入口。

本机开发使用环境变量开启注册。登录轮换当前浏览器的 Session ID 和 CSRF Cookie。同账号默认可保持 5 个会话，达到上限后淘汰最久未活动的会话。普通退出仅结束当前设备。修改或重设密码成功后，账号旧会话失效。

| 方法 | 路径 | 行为 |
| --- | --- | --- |
| GET | /auth/sessions | 返回本账号会话列表，含 `key`、`lastActiveAt` 和 `current` |
| DELETE | /auth/sessions/{key} | 撤销指定的其他会话 |
| DELETE | /auth/sessions/others | 保留当前会话并撤销其他会话 |

`key` 是会话撤销标识，会话凭据保留在 Cookie。被撤销设备的后续请求返回 401。默认部署维护本机会话注册表。启用双实例配置时，会话和账号会话索引由 Redis 共享。普通账号改密或重置密码后，服务端还会核对请求会话与账号的版本；旧版本不能继续访问。

登录、注册、恢复密码和开始体验分别按客户端地址限速。单实例的每分钟上限依次为 30、8、10、12 次。限速响应为 HTTP 429 / code 42901，并返回 `Retry-After`（秒）。

### 密码恢复码

- `POST /account/recovery-code` 需要登录、CSRF 和当前密码，请求 `{password}`，成功返回 `data:{recoveryCode}` 及 `Cache-Control: no-store`。只展示一次，生成时替换旧码。体验账号不能生成。
- `POST /auth/password/reset` 可匿名调用，同样需要 CSRF。请求 `{username,recoveryCode,newPassword}`。成功返回 200，恢复码被消费，提交后旧会话失效并清除该账号的登录失败计数。账号不存在、已停用或恢复码无效时统一返回 400。

### 修改本人昵称

登录后向 `PUT /api/v1/account/nickname` 发送包含 `nickname` 的 JSON 对象，并携带现有会话和 CSRF 令牌。昵称必填，最多 64 字，保存后返回当前用户资料。登录名仍用于登录。

### 2.2 体验账号

- `GET /trial/templates` 允许匿名访问，返回 `data:{enabled,templates}`。每个模板包含 `key` 和 `name`。关闭或无可用模板时返回 `{enabled:false,templates:[]}`。目录账号须启用、属于非临时账号且模板标识与目录 `key` 相同。可选配置的账号 ID 同时匹配才开放。
- `POST /trial/session` 允许匿名发起，需要 CSRF Token。请求字段 `templateKey` 指定模板，省略该字段（或请求体）时从可用模板随机选择。例子：

```json
{
  "templateKey": "college-life"
}
```

- 成功返回 200 和 UserVO，并像普通登录一样建立 Session、更新 CSRF Token。临时账号的 UserVO 含 `trial:true`，`GET /auth/me` 可恢复该标记。关闭时返回 403，指定模板不可用或随机池为空时返回 404，已有登录时返回 409。
- 体验会话通过原有日记、学习记录、重要事件接口增删改查。模板记录的接口 ID 始终为其原始 ID，首次修改产生自己的副本，删除只对本次体验隐藏。在列表筛选、分页、记录库、搜索和时间线统计之前先应用覆盖关系。
- 模板提供日记、学习和事件记录内容。内置模板还可为时间线提供年度标题和简介。模板账号的私人照片、人生阶段、笔记及关联 ID 仍受原有归属校验；借用记录的响应省略这些关联。访客可为自己的记录添加自己的关联资源。事件可关联访客自己的日记，模板日记有私人副本后才可以关联。`GET /diaries?ownedOnly=true` 在分页前只保留当前用户的日记及其私有副本；省略或传 `false` 仍含可借阅的模板日记。副本在日记列表和笔记关联的学习记录中均使用对应模板的公开记录 ID。
- 有效的业务 API 请求会续期。认证状态查询、CSRF、模板目录、插图、照片原图和缩略图加载不会续期。体验账号与会话的空闲时限都取 `MYLIFE_TRIAL_IDLE_TIMEOUT`（默认 30 分钟），已过期或禁用的会话返回 401。体验账号禁用修改密码。
- `GET /trial/illustrations/{id}` 向当前「大学四年」体验会话返回 WebP 二进制，`id` 是返回在 `illustrationId` 中的 ISO 日期。可选参数 `size=small|medium` 返回最长边 320 或 960 像素的缩略图（JPEG 或 PNG）；省略时返回原始 WebP。每次请求校验会话，响应禁止缓存。普通账号和其他体验模板读取该资源时返回 404。
- 「大学四年」的内置插图同时通过[相册接口](#9-照片接口)提供。模板相册中的描述修改和隐藏仅对本次体验的相册生效。
- `POST /auth/logout` 结束体验并清理临时账号数据。过期账号由后台定时清理。再次体验分配新账号并从模板开始。

## 3. 人生阶段接口

| 方法 | 接口 | 功能 |
| --- | --- | --- |
| GET | /life-stages | 阶段列表 |
| POST | /life-stages | 创建阶段 |
| GET | /life-stages/{id} | 阶段详情 |
| PUT | /life-stages/{id} | 修改阶段 |
| DELETE | /life-stages/{id} | 删除阶段 |
| PUT | /life-stages/order | 批量调整顺序 |
| PUT | /life-stages/{id}/media | 设置阶段照片（V1.0 补充接口） |

创建请求：

```json
{
  "name": "大学生活",
  "startDate": "2023-09-01",
  "endDate": "2027-06-30",
  "description": "我的大学阶段",
  "coverMediaId": "100",
  "sortOrder": 1
}
```

修改阶段时可附带读取时的 `expected` 对象，比较 `name`、`startDate`、`endDate`、`description`、`coverMediaId` 和 `sortOrder`；结束日期、说明和封面可为 `null`。快照不一致返回 HTTP 409、业务码 40901。旧客户端不传快照时仍兼容原请求。

阶段介绍 `description` 可空，最长 10,000 个 UTF-16 单元。批量排序请求中的每个阶段 ID 只能出现一次。介绍过长或排序项重复时返回 400。

设置阶段照片请求（对应数据库 `life_stage_media` 表，`mediaIds` 必须是数组，完整替换全部阶段照片关联；清空须传 `[]`，省略或传 `null` 返回 400）：

```json
{
  "mediaIds": ["100", "101"]
}
```

删除规则：关联的日记、学习记录和事件保留，`stage_id` 设置为空。

## 4. 日记接口

日记创建、完整更新、详情、列表、云草稿字段及归档支持可空的 weatherCode。可选值为 SUNNY、CLOUDY、OVERCAST、FOG、LIGHT_RAIN、HEAVY_RAIN、THUNDERSTORM、LIGHT_SNOW、HEAVY_SNOW、WINDY、RAINBOW。仅手动填写，省略或 null 表示未记录，完整更新时会清除原值。月详情 days[].weatherCode 仅在所选范围内当天已填的日记天气一致时返回对应编码，否则为 null。同一日期的 weatherCounts 给出各已填写天气编码的次数；无可见天气时为 {}。天气参与创建重试内容核对，未填写时沿用原摘要算法。

| 方法 | 接口 | 功能 |
| --- | --- | --- |
| GET | /diaries | 日记分页查询 |
| POST | /diaries | 创建日记 |
| GET | /diaries/{id} | 日记详情 |
| PUT | /diaries/{id} | 修改日记 |
| DELETE | /diaries/{id} | 删除日记；可带 `?expectedVersion=...`，版本冲突返回 409（40902） |

列表查询参数：

- `page`
- `pageSize`
- `keyword` 在标题或正文中查找连续文字。首尾空白会去除，百分号、下划线和反斜杠均按原文匹配。
- `from`
- `to`
- `stageId`

创建请求：

```json
{
  "title": "今天的记录",
  "content": "今天学习了 Spring Boot。",
  "recordDate": "2026-11-06",
  "stageId": "1",
  "mediaIds": ["100", "101"]
}
```

创建日记支持可选请求头 `Idempotency-Key`，值为带连字符的小写 UUID。同一账号重试一次保存时，应沿用首次请求的标识、标题、正文、记录日期、人生阶段和照片列表。照片按首次出现的顺序去重，未提供照片与空列表等价。首次成功和重复提交均返回 HTTP 201 及相同的 `data.id`。日记后来被编辑时，重试也只返回原 ID。

同一标识改用其他内容，或原日记已经删除，返回 HTTP 409（业务码 40904）。标识格式错误返回 HTTP 400。另写一篇日记应生成新标识，即使两篇内容相同。省略该请求头时，每次请求独立创建。

日记详情和列表中的 `version` 从 0 开始。修改时还须传入打开日记时读到的 `expectedVersion`，例如 `"expectedVersion": 0`。每次成功修改后版本加一。缺少版本返回 400，版本过期返回 409（业务码 40902）。客户端保留草稿，供用户核对最新内容后再次提交。

本人上传的照片仍通过 `mediaIds` 整组替换。体验日记详情另有可空的 `illustrationId`，指向模板插图。PUT 首次修改时从可见原稿继承插图，修改标题或日期也保留。传入可选的布尔字段 `removeIllustration` 为 true 时，只移除当前访客副本中的插图。省略、null 或 false 均保持现状。替换插图时上传个人照片，再同时提交 `mediaIds` 与移除标志。客户端不能指定插图来源。

### 最近删除（普通账号）

日记、知识笔记、学习记录和重要事件的原 DELETE 路径在同一事务内存档并从正式数据移除。保留期从删除时起算 30 天，体验账号保持原有删除行为。

| 方法 | 路径 | 结果 |
| --- | --- | --- |
| GET | /deleted-records?page=1&pageSize=20 | 当前账号的有效存档，按删除时间和存档 ID 倒序，标准分页，每页 1–100 条 |
| POST | /deleted-records/{id}/restore | 恢复到原业务 ID，版本加一。成功时 `data` 返回 `missingMediaCount`（未能找回的照片数）和 `categoryChanged`（分类是否改变） |
| DELETE | /deleted-records/{id} | 彻底删除当前账号的一份存档，成功返回 200、data 为 null |

列表字段为字符串存档 `id`、`recordType`（diary、study、event、note）、可空标题 `title` 和 UTC 时间 `deletedAt`、`expiresAt`。操作路径使用存档 ID。已处理、过期和他人存档统一返回 404。写操作要求有效会话和 CSRF。恢复时重新计入时间线，原图或阶段已删除的关联会略过。原分类已删除的笔记放入根分类「已恢复笔记」。关联记录有后续编辑时保留其新内容和关联选择。

### 4.1 日记云草稿

普通账号可以在 `/diary-drafts` 列出尚未发布的草稿。新日记草稿使用 `new.<UUID>`，已有日记使用 `edit.<日记ID>`。草稿内容独立存储。

- `GET /diary-drafts/{key}` 返回 `{revision, fields}`。尚无草稿时版本为 0，已清空的键保留递增版本。
- `PUT /diary-drafts/{key}` 接收 `{expectedRevision,fields}`。字段包括 `title`、`content`、`recordDate`、`weatherCode`、`stageId`、`mediaIds` 和 `baseVersion`。新日记的 `baseVersion` 可空。旧版 PUT 如与当前草稿完全相同，或旧版 DELETE 的草稿已清空，按幂等成功处理；其余版本冲突返回 409 与 `40907`。
- `DELETE /diary-drafts/{key}?expectedRevision=...` 清空当前版本的草稿。正式保存可携带 `X-Diary-Draft-Revision`，与日记保存同一事务清空对应草稿。新日记发布使用 `Idempotency-Key` 对应草稿 UUID，已有日记仍校验正式记录的 `expectedVersion`。

## 5. 知识分类接口

| 方法 | 接口 | 功能 |
| --- | --- | --- |
| GET | /knowledge/categories | 获取分类树 |
| POST | /knowledge/categories | 创建分类 |
| PUT | /knowledge/categories/{id} | 修改分类 |
| DELETE | /knowledge/categories/{id} | 删除分类 |

创建请求：

```json
{
  "name": "Java",
  "parentId": "1",
  "sortOrder": 1
}
```

删除规则：

分类根节点为第 1 层，最多 21 层。创建超出深度的节点，或将子树移到超出深度的位置会返回 400。存在子分类或知识笔记时删除返回 409。

## 6. 知识笔记接口

| 方法 | 接口 | 功能 |
| --- | --- | --- |
| GET | /knowledge/notes | 笔记分页 |
| POST | /knowledge/notes | 创建笔记 |
| GET | /knowledge/notes/{id} | 笔记详情 |
| PUT | /knowledge/notes/{id} | 修改笔记 |
| DELETE | /knowledge/notes/{id} | 删除笔记；可带 `?expectedVersion=...`，版本冲突返回 409（40903） |
| GET | /knowledge/notes/{id}/study-records | 分页查看历史学习记录 |
| GET | /knowledge/notes/options | 关联选项分页，只返回 ID、标题与创建时间 |

关联选项可按 `keyword` 搜索，或用 `id` 精确定位，分页记录字段为 `id`、`title`、`createdAt`。关联选项和历史学习记录均从 `page=1`、`pageSize=20` 开始，页大小 1–100。历史接口的 `data` 仍为当页数组；需要总条数时改用 `GET /study-records?noteId=...`。

列表支持 `keyword` 匹配标题或 Markdown 正文，支持 `categoryId` 筛选。按更新时间倒序，同一时间按 ID 倒序。

创建请求：

```json
{
  "title": "Java 线程池",
  "contentMarkdown": "# Java 线程池\n\n线程池的核心参数...",
  "categoryId": "10",
  "mediaIds": []
}
```

笔记列表和详情返回数字字段 `version`，初始为 0。PUT 须附带打开笔记时的 `expectedVersion`，成功后版本加一。缺少版本返回 400，版本过期返回 409（业务码 40903）。冲突时正文、分类和附件均保留上次成功保存的值。

### 6.1 知识笔记云草稿

普通账号通过 `/knowledge/note-drafts` 列出自己的草稿。条目含 `key`、`revision`、`title` 和 `updatedAt`。`GET /knowledge/note-drafts/{key}` 读取版号和可空的 `fields`。新笔记以 `new.<uuid>` 为键，已有笔记以 `edit.<id>` 为键。

- `PUT /knowledge/note-drafts/{key}` 接收 `{expectedRevision,fields}`。字段为 `title`、`contentMarkdown`、`categoryId`、`mediaIds`、`baseVersion`。草稿允许未填标题、正文和分类，已有笔记草稿须包含正式笔记版本，新笔记草稿的该字段可空。云稿正文上限为 100,000 个 UTF-16 单元，照片最多 50 张。较长的正式笔记不应被自动截断；保存正式内容与同步云稿是两种操作。
- `DELETE /knowledge/note-drafts/{key}?expectedRevision=...` 清空当时版本的草稿。旧版 PUT 与现有草稿相同、旧版 DELETE 的草稿已清空时按幂等成功处理；其余草稿版本冲突返回 HTTP 409，业务码 `40907`。新建笔记的云稿发布回执按实际创建字段比对，忽略 `expectedVersion`；附件按首次出现顺序去重，空数组和未传附件视为相同。旧回执仍可用原请求重试。草稿单独保存，正式笔记列表和个人 ZIP 仍读取已确认保存的正文。
- 创建笔记时可附加 `X-Note-Draft-Key` 和 `X-Note-Draft-Revision`；修改已有笔记时只附草稿版号，并继续发送正式记录 `expectedVersion`。发布及清除草稿在同一事务完成。新建请求使用同键同内容重试返回原 ID。

### 6.2 笔记删除

删除笔记时：

- 保留学习记录。
- 将学习记录的 `note_id` 设置为空。
- 保留原笔记标题快照。

## 7. 学习记录接口

创建支持可选请求头 `Idempotency-Key`（带连字符的小写 UUID）。同账号、同记录类型、同标识和原内容重试返回 201 及原 ID。相同标识用于不同内容或记录已删除返回 409（40906），格式错误返回 400。省略标识时每次独立创建。

列表及详情返回 `version`。修改时提交读取时的 `expectedVersion`。缺少版本返回 400，版本过期返回 409（40905），成功修改后版本加一。

| 方法 | 接口 | 功能 |
| --- | --- | --- |
| GET | /study-records | 学习记录分页 |
| POST | /study-records | 创建学习记录 |
| GET | /study-records/{id} | 学习记录详情 |
| PUT | /study-records/{id} | 修改学习记录 |
| DELETE | /study-records/{id} | 删除学习记录；可带 `?expectedVersion=...`，版本冲突返回 409（40905） |

查询参数：

- `page`
- `pageSize`
- `from`
- `to`
- `noteId`
- `stageId`
- `keyword` 按原文查找标题、内容、理解或问题。

创建请求：

```json
{
  "title": "学习线程池参数",
  "content": "今天学习了线程池的核心参数。",
  "understanding": "理解了核心线程数和最大线程数的区别。",
  "questions": "拒绝策略还需要进一步研究。",
  "studyDate": "2026-11-06",
  "noteId": "100",
  "stageId": "1"
}
```

## 8. 重要事件接口

创建支持可选请求头 `Idempotency-Key`（带连字符的小写 UUID）。同账号、同记录类型、同标识和原内容重试返回 201 及原 ID。相同标识用于不同内容或记录已删除返回 409（40906），格式错误返回 400。省略标识时每次独立创建。

列表及详情返回 `version`。修改时提交读取时的 `expectedVersion`。缺少版本返回 400，版本过期返回 409（40905），成功修改后版本加一。

| 方法 | 接口 | 功能 |
| --- | --- | --- |
| GET | /events | 事件分页 |
| POST | /events | 创建事件 |
| GET | /events/{id} | 事件详情 |
| PUT | /events/{id} | 修改事件 |
| DELETE | /events/{id} | 删除事件；可带 `?expectedVersion=...`，版本冲突返回 409（40905） |

创建请求：

```json
{
  "title": "完成 MyLife 基础设计",
  "eventDate": "2026-11-06",
  "description": "完成个人生活记录系统的设计。",
  "stageId": "1",
  "diaryId": "100",
  "mediaIds": []
}
```

列表支持 `from`、`to`（含边界）和 `stageId` 筛选，按事件日期、ID 依次倒序。列表记录与详情返回相同字段，照片 ID 列表无内容时返回 `[]`。

创建和修改都要求 `title` 与 `eventDate`。指定的人生阶段、日记和照片须属于当前账号。修改时，省略 `stageId`、`diaryId`、`description` 或将其传为 `null` 会清除对应值。照片关联按 `mediaIds` 整组替换，省略、传 `null` 或 `[]` 均会清除原有照片关联。

删除事件会解除其照片关联。日记、人生阶段和照片资源可继续使用。

## 9. 照片接口

| 方法 | 接口 | 功能 |
| --- | --- | --- |
| POST | /media | 上传照片 |
| GET | /media | 照片列表 |
| GET | /media/{id} | 照片详情 |
| GET | /media/{id}/content | 获取照片原图（首版） |
| PUT | /media/{id} | 修改照片描述和拍摄日期 |
| GET | /media/{id}/thumbnail | 鉴权缩略图 |
| DELETE | /media/{id} | 删除上传照片，或在本次体验相册隐藏模板配图 |

上传使用 `multipart/form-data`。

上传字段：

- 必填 `file`，照片文件
- 可选 `description`，照片描述，去除首尾空白后最多 500 字符
- 可选 `takenDate`，用户填写的拍摄日期，格式 `YYYY-MM-DD`。未知时留空。

上传成功返回：

```json
{
  "id": "100",
  "originalName": "photo.jpg",
  "mimeType": "image/jpeg",
  "sizeBytes": 102400,
  "description": null,
  "takenDate": null,
  "templatePhoto": false
}
```

删除仍被引用的照片时返回 409，包括阶段或年度封面、仍有内容的日记或笔记云草稿。原图成功返回实际图片 Content-Type 的二进制，不套 JSON；所有媒体访问都检查归属，客户端无权限不能通过静态 URL 绕过。

删除成功后媒体记录不可再读取。文件清理任务与记录删除同时提交，提交后立即尝试删除文件。清理失败时后台保留任务并重试。

上传格式为 JPEG、PNG、GIF 或 WebP。原始文件名含扩展名最多 255 个 Unicode 字符，文件名过长返回 400。单张最多 10 MiB、2000 万像素，每账号默认 256 MiB。容量超限返回 413，不能解码的文件返回 415。解码繁忙时上传返回 409，可稍后重试。原图响应禁止缓存。

列表和详情沿用 MediaVO。所有 MediaVO 都返回布尔值 `templatePhoto`，标记该照片是否是内置模板插图。`GET /media` 对「大学四年」体验访客先展示自己的上传照片，再按插图日期倒序展示模板配图。以合并并应用隐藏后的列表计算分页和总数。可选 `ownedOnly=true` 在分页前只保留当前用户上传的照片；省略或传 `false` 使用合并列表，不改变单张照片详情的读取规则。同一配图在各次体验使用同一个照片 ID，原图与年鉴插图接口读取同一份 WebP。模板账号在相册中另外上传的私人照片仅对该账号可见。

`PUT /media/{id}` 请求体示例：

```json
{"description":"毕业合影","takenDate":"2026-06-22"}
```

更新可携带读取时的快照 `"expected":{"description":null,"takenDate":"2026-06-21"}`，两项均须出现，值均可为 `null`。与当前可见资料不一致时返回 409，需重新读取后再编辑；省略 `expected` 时仍兼容原有更新方式。

`description` 最多 500 字符，保存时去除首尾空白。省略、`null` 或空白会清空描述。成功返回 200 和更新后的 MediaVO。访客修改模板配图时仅保存本次体验的照片资料。对模板配图调用 DELETE 后，本次体验的相册列表、照片详情和相册原图均无法读取该配图，年鉴和日记的插图入口仍按原有规则读取。其他访客和新会话仍读取模板的原始内容。

`takenDate` 支持 1000–9999 年的有效日期。旧图片的拍摄日期为 `null`。更新时省略该字段会保留日期，显式传 `null` 会清空。上传时间和模板清单日期独立保存。

`GET /media/{id}/thumbnail?size=small` 支持 `small` 和 `medium`，最长边分别为 320、960 像素。缩略图保比例，不放大小图，不带原图元数据，GIF 取首帧。响应为 JPEG 或 PNG，禁止缓存，权限和相册隐藏规则与原图一致。临时生成繁忙返回 409，可稍后重试。缩略图按需生成，无需备份派生文件。

## 10. 年度资料接口

| 方法 | 接口 | 功能 |
| --- | --- | --- |
| GET | /year-profiles | 年度资料列表 |
| GET | /year-profiles/{year} | 读取用于编辑的年度资料和版本 |
| PUT | /year-profiles/{year} | 创建或修改年度资料 |
| DELETE | /year-profiles/{year} | 删除年度资料 |

请求：

```json
{
  "expectedVersion": 0,
  "title": "技术探索与成长",
  "summary": "这一年开始系统学习 Java。",
  "coverMediaId": "100"
}
```

年度资料通过 `user_id + year` 唯一确定。两个回顾写入示例均假设读取时 `version` 为 0；更新时必须使用实际读到的版本，不能硬编码为零。

年份范围为 1000 至 9999。重复 PUT 更新同一年度资料，省略封面或显式传 null 清除封面。删除年度资料保留当年的业务记录。

`GET /year-profiles/{year}` 在尚未保存年度资料时也返回 `year`、`version` 和 `highlights`；`id`、`createdAt`、`updatedAt` 等空字段可省略。

年度资料列表及编辑详情的 `highlights` 按选择顺序返回精选。每项含 `type`、字符串 `id`、`title` 和可空的 `date`。`type` 为 `diary`、`event` 或 `photo`。照片时间取拍摄日期。界面按选中年列出日记和事件候选，照片取自整本相册，也可选无拍摄日期的照片。服务端校验归属，不要求所有来源均属于所选年份。已删除或失去归属的源记录会从结果中略过。

PUT 可携带 `highlights`，将 `{type,id}` 数组按传入顺序替换可见精选。空数组清空可见项，省略或显式传 null 保留当前精选。进入最近删除的日记和事件暂时隐藏，仍占用 20 项上限；更新精选不丢失这些关联，可见项加隐藏项超限时返回 409（40901）。恢复原记录后重新显示，彻底删除后释放名额。精选日记或事件进入最近删除、恢复，以及精选照片删除时，相关年度的版号会递增。重复项返回 400，引用不存在或其他账号的记录返回 404。版号与年度回顾共用，旧版提交返回 409。删除回顾同时清空其精选关系，原日记、事件和照片保留。

编辑端提交已读取的 `expectedVersion`，年度删除通过查询参数携带该版本。版本不符返回 409 与 `40908`。年月回顾清空后保留版本，供后续编辑和重建使用。年度 PUT、DELETE 和月度 PUT 省略版本时按 0 比较，不允许借省略版本跳过并发检查。

### 10.1 月度资料

`GET /month-profiles/{year}/{month}` 读取当前可见的月度回顾，`PUT /month-profiles/{year}/{month}` 保存。年份 1000 至 9999，月份 1 至 12。两个操作的 `data` 均为 `{year, month, title, summary, coverMediaId, version}`。空月的三个资料字段均为 `null`。保存时提交读取到的 `expectedVersion`。

```json
{"expectedVersion":0,"title":"毕业的六月","summary":"拍了毕业照，也回到教室看了最后一眼。","coverMediaId":"10"}
```

标题最长 120 字，正文最长 10000 字，保存前去除首尾空白。传 `null` 或空白可清除文字。为兼容旧标题编辑器，省略 `title` 清除标题，省略 `summary`、`coverMediaId` 保留其原值。显式传 `null` 可取消封面关联。封面必须是本人相册的照片，其他账号的照片返回 404。

每个账号每月有一份回顾。体验账号可继承内置「大学四年」的标题和正文。访客编辑的回顾及自选封面保存在本人的体验会话数据中。年度详情的 `months[]` 返回 `title`、`coverMediaId` 和 `hasSummary`，完整正文由月度回顾读取接口返回。月份详情沿用 `title` 和 `days`。

## 11. 时间线接口（首版核心）

| 方法 | 接口 | data 形状 |
| --- | --- | --- |
| GET | /timeline/years | 年份摘要数组 |
| GET | /timeline/years/{year} | 年度资料、12 个月度概况、事件摘要分页 |
| GET | /timeline/months/{year}/{month} | 月份详情对象：year、month、title、days 日期概况列表 |
| GET | /timeline/days/{date} | 当日三类摘要与独立分页元数据 |

### 11.1 公共统计规则

四级支持 types=diary,study,event；省略为全部，空串或未知值 400，重复值去重。年鉴边界、年份概况、年/月/日详情支持可选 `stageId`（正整数 ID），只匹配记录显式关联的当前账号阶段。数量、代表摘要、列表和分页应用相同条件。体验模板的原稿不继承模板阶段。筛选后，有匹配记录的年份可继续展示它的年度资料。

日记用 recordDate，学习用 studyDate，事件用 eventDate。各业务对象分别计一条，事件关联日记仍为不同类型；UI 不把总数说成发生了几件事。筛选未选中的类型数量为 0、数组为空。hasRecords 等于筛选后数量之和大于 0，年度及月度资料不计数。

合法但无记录的时间段返回 200；空月份详情保留请求的 year、month 及可空的 title，days=[]；空日期详情的记录列表为空、数量为 0。非法年月日 400。月份 days 的稀疏结果由前端补齐完整合法日期长廊（V1.2 替代默认月历）；年度必须给出 12 个月。稳定排序：年份、月份、日期升序；同类同日按 createdAt、数值 ID 升序。客户端年鉴缓存键包含阶段和记录类型。

### 11.2 年份总览

fromYear/toYear 必须同时提供或同时省略，显式范围含边界且跨度 ≤200 年。省略时返回当前用户所有有业务记录或年度资料的年份，不固定演示年份；响应只含这些年份，空节点由前端补。只有年度资料的年份仍返回，但 hasRecords=false。

```json
{
  "code":0,"message":"success","data":[
    {"year":2025,"title":"慢慢找到方向","summary":"这一年的回顾","coverMediaId":null,
     "diaryCount":3,"studyCount":2,"eventCount":1,"hasRecords":true,
     "preview":{"type":"diary","id":"100","date":"2025-11-09","title":"开始记录自己","snippet":"今天想把这些日子留住。","stageId":null,"coverMediaId":null,"createdAt":"2025-11-09T08:00:00Z","updatedAt":"2025-11-09T08:00:00Z"}}
  ]
}
```

### 11.3 年度详情

参数 types、eventPage（默认 1）、eventPageSize（默认 20、最大 100）。data 为：

```text
{year,title,summary,coverMediaId,
 months:[{month,title,diaryCount,studyCount,eventCount,hasRecords,preview:TimelineEntrySummary|null}],
 events:[TimelineEntrySummary],
 eventPagination:{page,pageSize,total,pages}}
```

事件按 eventDate 升序、数值 ID 升序；全年所有匹配事件参与统计，但摘要只返回当前页，禁止偷偷截断。筛选不含 event 时 events=[]、total/pages=0。

### 11.4 月份详情

参数 `types` 可选。data 为 `TimelineMonthDetail`，包含请求的年月及日期概况列表：

```json
{
  "year": 2025,
  "month": 11,
  "title": null,
  "days": [
    {
      "date": "2025-11-09",
      "diaryCount": 2,
      "studyCount": 1,
      "eventCount": 0,
      "hasRecords": true,
      "preview": {
        "type": "diary",
        "id": "100",
        "date": "2025-11-09",
        "title": "开始记录自己",
        "snippet": "今天想把这些日子留住。",
        "stageId": null,
        "coverMediaId": null,
        "createdAt": "2025-11-09T08:00:00Z",
        "updatedAt": "2025-11-09T08:00:00Z"
      }
    }
  ]
}
```

days 只返回当月有匹配记录的日期，按日期升序。空月仍返回对象，例如 `{"year":2025,"month":11,"title":null,"days":[]}`。不是分页，不含正文，不加载图片文件。

2026-11-27 起，月份 data 从日期概况数组调整为详情对象，旧客户端改为读取 `data.days`；后端、前端和显式开发 Mock 必须一起更新。原有日期统计、筛选和 preview 含义保留。该变更保留月份代表记录的统计语义。当前的可编辑资料见 §10.1。

### 11.5 日期详情与摘要

参数：types；diaryPage/studyPage/eventPage 各默认 1；pageSize 默认 20、最大 100，分别作用于三类分组。

```text
{date,
 diaries:[TimelineEntrySummary],studyRecords:[TimelineEntrySummary],events:[TimelineEntrySummary],
 counts:{diaryCount,studyCount,eventCount},
 pagination:{diary:{page,pageSize,total,pages},study:{page,pageSize,total,pages},event:{page,pageSize,total,pages}}}
```

counts 是当日所有匹配记录数，不能用当前页数组长度计算当日总数。未选择的类型 total/pages 为 0；超出页码返回空数组但保留真实 total/pages。

统一 TimelineEntrySummary：

```json
{"type":"diary","id":"100","date":"2025-11-09","title":"开始记录自己",
 "snippet":"今天想把这些日子留住。","stageId":null,
 "coverMediaId":null,"createdAt":"2025-11-09T08:00:00Z","updatedAt":"2025-11-09T08:00:00Z"}
```

snippet 为不超过 160 Unicode 字符的纯文本摘要，无 HTML；学习无标题时允许 null，由 UI 显示“学习记录”。coverMediaId 为可空的关联照片 ID，不返回文件路径。点击后调用 /diaries/{id}、/study-records/{id}、/events/{id} 获取完整 VO。

该摘要/分页设计改变早期日期详情整篇正文的假设。前端类型、Mock 和后端需一并升级；当前没有消费者完成声明，不宣称向旧前端完全兼容。

### 11.6 后续月内片段

新增 GET /timeline/entries，参数 from/to（必填，范围不超过 366 天）、types、stageId、page/pageSize，返回标准 PageResponse<TimelineEntrySummary>；按 date、type（diary/study/event 顺序）、数值 ID 升序。首版长廊使用 §11.7 的单条代表摘要，无需完整混合片段接口，不因规范保留而提前实现。

### 11.7 V1.2 长廊代表记录扩展

§11.2—11.4 示例中的 `preview` 为已实现的代表摘要。URL 仍为 `/api/v1`，统计、事件分页、日期分页和已有字段含义保持不变；实施时同步后端 DTO、查询、前端类型和 Mock。

| 返回位置 | 扩展字段 | 上限与空值 |
| --- | --- | --- |
| `/timeline/years` 每个年份项 | `preview: TimelineEntrySummary` 或 null | 每年最多 1 条；只有年度资料或筛选无匹配时 null |
| `/timeline/years/{year}` 的 `months[]` 每项 | `preview: TimelineEntrySummary` 或 null | 每月最多 1 条；12 个月均保留，空月 null |
| `/timeline/months/{year}/{month}` 的 `days[]` 每项 | `preview: TimelineEntrySummary` 或 null | 每个返回日期最多 1 条；前端补的空日为 null |

代表记录在该时间桶内应用当前用户、业务日期和 `types` 等已支持筛选后，优先取重要事件。候选记录按业务日期升序，同日依次取事件、日记、学习，同类再按创建时间和数值 ID 升序。它是一条明确来源的真实记录，不是 AI 总结、情绪评分或人工精选。日期同类分页原有排序不改。

日概况的独立字段 `days[].coverMediaId` 优先取代表记录的封面，没有时取同日同筛选下可见的事件或日记照片；不改写 `preview.coverMediaId` 的归属。

复用 §11.5 摘要定义，`snippet` 最多 160 Unicode 字符；封面只取所选记录已有合法关联照片，无图为 null，不跨记录找装饰图，不为学习记录新增媒体模型。显示正文仍请求对应业务详情接口，禁止将代表摘要当作完整内容。

年度概况和详情优先使用本人年度资料。体验访客没有该年资料时可读到内置模板的 `title` 和 `summary`。内置模板文字只用于浏览时间线，个人年度资料接口、封面 ID、导航边界和记录计数沿用各自的归属规则。显式按账号 ID 配置的普通模板不提供年度资料。各字段显示缺失时可回退到 `preview`，并标为“记录片段”。筛选不改写年度资料。「大学四年」的年度概况和详情可附带年度封面的 `illustrationId`。月份与日期的 `preview` 可使用同一日期的插图日记，并返回 `preview.illustrationId`。 月份优先使用可见的指定月份代表图。指定日记不可见或月份未配置代表图时，使用月内日期最早的可见插图日记。隐藏模板原稿或写入私人副本后，原稿不再参与访客的插图预览。保留插图的副本按修改后的记录日期参与预览。日记详情可返回 `illustrationId`，独立于可编辑的 `mediaIds`。月份的 `title` 来自独立月度资料，记录类型、阶段筛选、记录改期及删除只影响计数和 `preview`。月度封面优先使用用户选择的照片，未选择时由 `preview` 提供代表图。「本月概况」分别展示用户写的回顾和代表记录的「本月片段」。

统计与代表记录读取使用相同筛选，但不因摘要关联照片而重复计数；禁止循环调用每个月/每天的详情接口或逐桶 SQL。实现用批量查询/分桶选取并检查实际查询次数和计划。年份代表摘要按显式 `fromYear/toYear` 窗口获取（既有上限 200 年）；客户端只请求当前所需范围，不因首屏展示四个年份就拉取全部历史摘要/原图。省略范围时仍保留既有“所有有资料年份”契约，调用者须控制使用场景。

代表记录无匹配时为 null；删除、日期迁移、照片引用改变后，失效原/新年、月、日的统计与代表摘要缓存。所有媒体仍走鉴权读取。切层与手势坐标属于前端状态，不增加“缩放”“惯性”或像素位置后端接口。

### 11.8 已实现：浏览定位范围

`GET /timeline/bounds?types=diary,study`，沿用登录及类型校验规则。types可省略，不接受客户端指定用户归属。成功200，data为：

```json
{"firstDate":"2021-01-01","lastDate":"2027-01-01","recentDate":"2026-11-11"}
```

firstRecordDate/lastRecordDate 只取筛选后日记、学习记录、重要事件的首末日期，不计年月资料，无记录均为 null。firstDate/lastDate为当前用户、当前筛选下的业务记录日期及本人年、月资料锚点的最小/最大值。年度资料以 1 月 1 日为锚点，含标题、正文或封面的月度回顾以月初为锚点。recentDate仅取筛选后、不晚于服务端业务今日（Asia/Shanghai）的最近业务日期，不使用preview的最早代表记录，也不把未来记录当成“最近已发生”。没有匹配时对应字段显式null；只有年、月资料时范围可有值，recentDate仍为null。

服务端按类型做日期MIN/MAX聚合，另查个人年、月资料的日期界限，不返回正文、标题、用户ID或全部记录。显式开发 Mock 采用同样语义。写入、删除、改期、筛选和身份变化后，定位操作须读取新范围；迟到响应不可改变另一身份/筛选的镜头。

“查看全部记录”按真实范围拟合；前端单个视口最多200年，更长跨度明确提示分段定位，不假装已经显示全部。宽范围按20年桶加载摘要，普通范围按4年桶；不是在每个滚轮事件请求bounds。“回到最近记录”在recentDate为null时提示当前筛选没有已发生记录，失败不跳到今天代替。

### 11.9 私人记录库目录

`GET /api/v1/timeline/page-index` 接受与时间线相同的可选 types、stageId。返回 dates（当前账号全书可见日记、学习记录和事件的日期，去重升序，首日为第 1 页）和 matchingDates（筛选命中日期，同样去重升序；无筛选为 null，无匹配为 []）。两者只含 YYYY-MM-DD 日期，不含文章。折页和定位保留记录标识，增删、恢复、改期、导入或切换账号后重新读取，不持久化页码。

`GET /api/v1/timeline/records` 使用当前会话，types 沿用三类时间线筛选，q 最多 200 字符，按字面匹配标题、正文和学习理解/问题。page 从 1 开始，pageSize 默认 20、最大 100。返回统一分页结构，records 每条含 type、字符串 id、date、可空 title、snippet 和可空的字符串 coverMediaId。按业务日期降序、类型代码升序、数值 ID 降序稳定混排，统计与分页使用同一账号和条件。全文与照片按选中项另行读取。

目录日期定位的两个 GET 接口均需登录。必填 date 为 1000—9999 年的有效日期（YYYY-MM-DD），可选 q、types 与目录同义。两者都使用会话内账号及体验模板可见性，不接受外部账号 ID，不返回正文。

- `/api/v1/timeline/records/calendar`：date 所在月份的标记数组，每条含 date、type（diary、study 或 event）。同日同类仅一条，最多 93 条。
- `/api/v1/timeline/records/position`：offset 为日期严格晚于 date 的记录数，count 为当天条数；previousDate、nextDate 为更早、更晚最近的有记录日期，不存在时省略。count 非零时日期首条所在页为 floor(offset / pageSize) + 1。读取原目录页时仍沿用原筛选，不把 date 作为过滤条件。

### 私人年鉴

下表路径相对 `/api/v1/yearbook`。均需登录，写入沿用 CSRF。只读取本人可见的生活日记、学习记录和重要事件。体验账号沿用模板可见 ID，封面、折角和补写对每个体验账号独立。日期为上海日历日，记录 ID 为字符串。

| 方法和路径 | 输入及返回的 data |
| --- | --- |
| GET /cover | cover 包含 title（书名）、dedicationTitle（扉页标题）、dedication（寄语）、version。外层 firstYear 和 lastYear 取截至今天全部可见日记、学习和事件的年份边界，无记录均为 null。空刻度与独立回顾不计入。 |
| PUT /cover | title 非空最多 24 字符，dedicationTitle 最多 48 字符，旧客户端省略或传 null 时保留原标题。dedication 最多 500 字符。扉页标题与寄语可分别传空串恢复默认显示。expectedVersion 首次为 0。返回新版封面，版本过期返回 409。 |
| GET /memories | 默认返回往年同月同日的日期数组，按日期倒序。random=true 时在今天之前按有记录的日期等概率抽一天，previous 可传上次日期。没有候选时返回空数组。 |
| GET /bookmarks | 返回折页列表，每项包括 type、id、date、title。按日期降序、类型升序、数值 ID 升序排列。 |
| PUT /bookmarks/{type}/{id}?folded=true | type 为 diary、study、event。true 折起，false 取消，重复设置效果相同。 |
| GET /photos/{mediaId}/entries | 返回关联日记和事件，结构和排序同折页列表，先校验照片访问权限。内置插图依据清单关联仍可见的模板日记原稿或保留该插图的副本，不以可修改的拍摄日猜测关联。 |
| GET /diaries/{diaryId}/afterthoughts | 按追加顺序返回 id、writtenOn、content。 |
| PUT /diaries/{diaryId}/afterthoughts/{key} | 请求体 content 非空最多 2000 字符。key 为一次提交的 UUID，同内容重试返回列表，换内容复用或删除补写后重放该键返回 409（40901）。未来日记不可补写。 |
| DELETE /diaries/{diaryId}/afterthoughts/{id} | 清除本人指定补写的正文，保留防重放标记，不改日记原文。 |

年鉴附加资料独立于原记录，当前文字导出和个人 ZIP 不包含封面、折角及补写。

## 12. 搜索接口

GET /api/v1/search，参数 q、types、stageId、from、to、page、pageSize。需要登录。q 必传，原始输入最多 200 字符。去首尾空白后为空时按日期浏览当前账号的内容，返回正文开头作为摘要。types 可选 diary,note,study,event,media，支持逗号分隔，省略表示全部，空值或未知值返回 400。分页从 1 开始，pageSize 默认 10，最大 100。

`from` 和 `to` 可分别省略，格式为 `YYYY-MM-DD`，包含边界；笔记按 UTC 创建日期，照片优先按拍摄日期、未设置时按入库日期。体验相册内置插图未修改拍摄日期时，缺少拍摄日期会优先采用清单中的对应日期。访客显式清空拍摄日期时回退到入库日期，其余记录按业务日期筛选。`stageId` 可省略，匹配属于当前账号且显式关联该阶段的记录。笔记和照片没有人生阶段，指定阶段时不会命中这两类结果。日期范围无效或阶段 ID 非正整数时返回 400。

按字面查找标题或正文中的连续片段。学习记录还匹配理解和问题；照片匹配原文件名和当前可见的描述。每次在单个字段内匹配，百分号、下划线和反斜杠都是普通字符。结果摘要取自命中的字段，空关键词返回正文开头，正文为空时摘要为空字符串。数据库查询绑定关键词和当前用户 ID。记录库接口沿用年鉴的三种类型。

返回统一分页，记录含 type、字符串 id、可空 title、date、纯文本 snippet 以及可空的字符串 coverMediaId。搜索和目录的封面字段语义一致。两者可附加 illustrationId（YYYY-MM-DD），仅对应当前体验会话可见且与插图清单匹配的原稿或保留插图的副本，改期不改变资源日期。日记与事件取当前用户拥有的首张关联照片，照片结果取自身 ID，其他记录或没有可用照片时为 null。结果日期与上述日期筛选使用相同规则。结果按日期降序、类型代码升序、数值 ID 降序。摘要最多 160 字符，包含命中位置附近的文本。

## 13. 数据导出与备份

### 13.1 文字导出（JSON 与 Markdown）

`POST /exports`，请求示例：

```json
{"format":"markdown","include":["diaries","knowledge"],"from":"2026-01-01","to":"2026-12-31","categoryId":"10"}
```

- `format` 接受 `json` 或 `markdown`。`include` 为 `diaries`、`studyRecords`、`events`、`yearProfiles`、`monthProfiles`、`knowledge`、`stages` 中一项或多项，禁止重复。
- `from` 和 `to` 可省略或传 `null`，日期边界计入。日记、学习和事件使用业务日期，知识笔记使用 UTC 创建日期，年度、月度资料和人生阶段按时间范围相交，月度包含起止日期所在月。进行中的阶段结束日期为空。
- `categoryId` 可省略，接受当前账号拥有的分类 ID 字符串，应用于选中的知识笔记，包含子分类。未选知识笔记却传分类返回 400；不存在或他人分类返回 404。
- 成功时下载 `application/json` 或 `text/markdown; charset=UTF-8` 文件，带附件名与 `Cache-Control: no-store`。错误使用常规 JSON 响应。最多 5000 条、16 MiB，超限返回 413；同实例同一时刻生成一个文字导出，忙时返回 409。

JSON 保留原 `schemaVersion`、`exportedAt`、`scope`、`limitations` 和各已选类型数组，只有在指定筛选时才增加 `from`、`to`、`categoryId`。Markdown 按类型组织日期、标题、正文及可读的关联信息。两种格式均由当前会话确定数据所有者，均不打包照片原件。

### 13.1.1 完整资料 ZIP

`POST /exports/archive` 需要有效普通账号会话与 CSRF，成功返回 `application/zip`、附件下载和 `Cache-Control: no-store`。ZIP 的 `records.json` 包含 `schemaVersion`、`exportedAt`、日记、学习记录、重要事件、年度资料、月度资料（`monthProfiles`，含标题、正文和封面 ID）、人生阶段、知识分类树、知识笔记和照片元数据。私有原图位于 `photos/<id>.<格式>`，通过照片清单中的路径和记录 ID 关联。当前导出格式为 2，每个照片清单条目包含原图的十六进制 SHA-256。资料包不含云草稿、最近删除内容、私人年鉴封面、折角及补写。生成期间如果照片不可读或校验不符，本次导出失败。

年度资料可含有序 `highlights`。导入时按新日记、事件和照片 ID 重建引用。旧资料包可省略这个字段；目标账号已经存在同年回顾时，保留目标回顾及其精选。

账号凭据、恢复码、服务器文件路径和派生统计无需随资料导出。每个受限集合最多 10,000 条，JSON 最多 64 MiB，原图合计最多 256 MiB，超限返回 413。已有任务在生成或下载时返回 409。原图缺少摘要、长度或校验值与上传记录不一致，或格式无法用于恢复时停止导出，同步导出返回 409。体验账号返回 403。开发 Mock 仅保留选择性 JSON 下载。

双实例配置另提供后台 ZIP 接口。任务状态保存在 MySQL，下载从共享私有存储读取。以下接口均需普通账号登录，提交任务还需 CSRF。

| 方法 | 路径 | 成功响应 |
| --- | --- | --- |
| POST | /exports/archive/jobs | 200，创建任务，已有等待或执行中的任务时返回该任务 |
| GET | /exports/archive/jobs/latest | 200，`data` 优先返回当前账号等待或执行中的任务，否则返回最近 24 小时内最后更新的任务，无可见任务时为 `null` |
| GET | /exports/archive/jobs/{id}/file | 200，`application/zip` 附件，`Cache-Control: no-store` |

任务对象含字符串 `id`、`status` 和可空的 `error`。状态为 `queued`、`running`、`ready` 或 `failed`。产物就绪后可下载 24 小时。任务属于其他账号、产物尚未就绪或已过期时返回 404。默认单实例部署使用同步 ZIP 接口。

### 13.2 后续按范围打包

后续可增加按选定范围打包 Markdown、索引 JSON 和选定媒体的 ZIP。当前的完整资料 ZIP 见 §13.1.1。

### 13.3 AI 分析资料包（后续）

POST /exports/ai-package，使用 §13.1 的 include/from/to/categoryId 范围参数，不接受任意文件路径。返回 ZIP，包含所选记录、照片描述和分析提示词；默认且本阶段不含原图。下载前显示选择范围及隐私提示，服务端不调用外部 AI、不自动发送资料。

### 13.4 个人资料导入

| 方法 | 路径 | 请求 |
| --- | --- | --- |
| POST | /imports/archive/inspect | 请求体为 ZIP 原始字节，`Content-Type: application/zip` |
| POST | /imports/archive | 同一 ZIP 原始字节，附上 `X-Archive-Confirmation` 检查凭据 |
| POST | /imports/archive/apply-inspected | 不附 ZIP；携带相同的 `X-Archive-Confirmation`，使用预检保留的副本 |

三个接口均需要普通账号登录和 CSRF 校验，体验账号返回 403。兼容 MyLife 的格式 1 和 2，要求清单、原图、声明大小及关联一致，格式 2 校验每张照片的 SHA-256。请求体最多 324 MiB，原图合计最多 256 MiB，单张照片最多 10 MiB。原图仍计入当前账号的存储配额。

检查接口返回 200，`data` 包含 `fingerprint`、`confirmation`、`schemaVersion`、`counts`、`existingPeriods`、`imported`。计数对应包内各记录类型，`existingPeriods` 列出保留的已有年份或年月，`imported` 表示当前账号已成功导入该包。检查读取并校验资料包，对尚未导入的包预检账号可用容量，超限时返回 413。默认不复用；预检指定 `?reuse=true` 时，未导入时同一服务实例最多保留一份只读资料包供原账号确认，最长 5 分钟。被替换、过期或消费后不可继续复用。复用返回 404 时可改走原有接口提交同一 ZIP 和确认凭据。

确认时复核当前账号的年月冲突。预览已失效（40910）应重新检查；服务繁忙（40901）可保留预览后重试。其余业务记录分配新 ID，重建照片、阶段、分类、笔记与记录关联。同年月的已有回顾会保留。写入和导入回执在同一数据库事务中提交。相同资料包再次提交时返回原成功结果，`imported` 仍为 `true`。无效资料返回 400，超过请求体或存储配额返回 413。

## 14. API 统一开发要求

后端处理的 API 响应附带服务端生成的 `X-Request-Id`。使用它可以定位服务端记录的实例、接口和耗时。客户端可读该值用于反馈问题，业务重试仍沿用各接口自己的幂等约定。

1. 所有业务接口必须检查登录状态。
2. 所有业务数据必须验证 `user_id`。
3. 所有详情、修改和删除接口都必须验证资源归属。
4. 所有写请求必须经过 CSRF 校验。
5. 所有请求参数必须进行校验。
6. 所有接口统一异常响应。
7. 分页默认 20 条，最大 100 条。
8. 所有多表写入必须考虑事务。
9. 文件上传必须检查真实文件类型。
10. 任何接口都不能返回密码哈希或服务器绝对路径。

**接口文档是前后端共同遵守的契约。接口发生变化时，必须同步修改本文档。**

## 15. V1.1 契约修订与实施边界

| 修订 | 影响 | 阶段 |
| --- | --- | --- |
| 注册不自动登录、删除 200 JSON、CSRF 生命周期 | 前端认证流程和 Mock 同步 | 首版 |
| 时间线明确 types、计数、空日期和范围 | 四级查询与缓存键统一 | 首版 |
| 日期/年度事件摘要分页 | 改变原整篇数组假设，正文改走详情 API | 首版 |
| JSON 导出精简范围 | 不把文件响应套 JSON 包装、不误称完整备份 | 首版 |
| PUT 媒体元数据、takenDate | 已新增 V15 迁移，见 §9 | 已实施 |
| 鉴权缩略图 | 320 / 960 像素，按需生成，见 §9 | 已实施 |
| 搜索笔记日期与阶段语义 | 日期取 UTC 创建日期，阶段过滤仅用于三类时间线记录，见 §12 | 已实施 |
| 恢复 validationId 协议 | 修改早期前端直接重复上传的形状 | 后续 |

双主题仅本地外观状态，不新增接口。年度心路的 V1.3 待实施协议见 §16；年度精选和日记补写已分别列在年度资料与私人年鉴小节。其他未确定的能力（如模糊日期）不添加“占位可调用”的 API。文档有接口不等于服务器支持。

详情 VO 需在模块实施时补齐 OpenAPI，至少覆盖 ID、所有公开业务字段、mediaIds、createdAt/updatedAt 和可空关联；不得返回 Entity 的内部字段。多设备会话、昵称修改和注销复核见 §2；资料包任务见 §13。具体资源限额以部署配置为准；尚未覆盖的字段以当前响应类型与验证结果核对。

## 16. V1.3 年度心路接口（待实施）

2026-11-11 仅确定目标协议，当前服务器不因此自动支持这些端点。S1 连续缩放复用 §11，不新增缩放请求、不传鼠标坐标。年度心路尚未实现，设计草案见 [03 §10](03-数据库设计文档.md#10-v13-年度心路存储待实施)。本节保留当时的设计背景，现行文字导出的七种类型及限制以 §13.1 为准。

### 16.1 范围读取

`GET /year-reflections?fromYear=2021&toYear=2025`，沿用 `/api/v1` 前缀及 ApiResponse 包装；要求已登录。两个整数参数都必填，1000—9999，含边界，fromYear≤toYear 且 `toYear-fromYear+1≤200`，非法返回 400。不得接受 userId、types 或任意排序；心路属于当前用户，与生活/学习/事件筛选无关。

成功 200，data 示例：

```json
{
  "fromYear": 2021,
  "toYear": 2025,
  "items": [
    {"year":2021,"position":-420,"note":"那一年很难，但我开始学会照顾自己。","version":"1","updatedAt":"2026-11-11T03:00:00Z"},
    {"year":2023,"position":0,"note":null,"version":"2","updatedAt":"2026-11-11T03:01:00Z"},
    {"year":2025,"position":null,"note":null,"version":"3","updatedAt":"2026-11-11T03:02:00Z"}
  ]
}
```

items 按 year 升序，只返回已存在的本用户行，包含恢复未设置后的空值行；从未创建的年份不返回，前端按 position=null、note=null、expectedVersion="0" 解释。实际存在的空行必须保留其非零版本。version 为十进制正整数字符串，不用 JS number 参与计算；updatedAt 为 UTC 时间戳。未来年度遵循 §1.4 的未来标记，不能当成已发生经历。

### 16.2 原子批量保存

`PUT /year-reflections/batch`，登录态及 CSRF 必须有效。一次统一保存本次改动的 1—50 个年份；只包含脏项，禁止重复年份与未知字段。每个对象所有字段均必填，可空值必须显式传 null：

```json
{
  "changes": [
    {"year":2021,"position":-300,"note":"现在回看，我仍记得当时的勇气。","expectedVersion":"1"},
    {"year":2022,"position":0,"note":null,"expectedVersion":"0"},
    {"year":2025,"position":null,"note":null,"expectedVersion":"3"}
  ]
}
```

position 为 [-1000,1000] 的整数或 null；负数显示在下方、正数在上方，仅是布局值，不在 UI 显示得分。0 是明确设在中间，null 是未设置；null 位置要求 note=null。note 为纯文本或 null，trim 后空串归一化 null，最多 280 Unicode 码点（前端不能仅按 UTF-16 length 校验）。year 为 1000—9999 的整数。expectedVersion 为无前导零的十进制非负字符串，需在服务端有符号 BIGINT 安全范围内；"0" 专用于预期从未创建。

服务端从会话获取 user_id，对 changes 按年份排序，在一个事务中校验版本并全部应用：

- 期望 0 且行不存在：插入 version=1；行已存在（即使 position=null）为冲突。
- 期望 >0：要求该用户该年存在且版本相等；条件更新成功后 version+1，并更新 updated_at。不存在或版本不同为冲突。
- 清除位置用本接口的 null 更新，保留行与版本；不提供物理删除端点，避免旧页面凭版本 0 重新创建覆盖新状态。
- 任一项冲突/失败则整批回滚；只对本业务唯一键竞争转为版本冲突。并发同版本提交必须至多一个成功；不能以“最后写入赢”默默覆盖。

成功 200，data 为 `{"items":[...]}`，items 采用 §16.1 的完整对象、按年份升序，恰好对应提交年份，包含归一化值和新版本。后端没有修改后也要遵守统一的版本更新规则，不能依赖 MySQL changed-rows 偶然判定冲突；前端无变化则不提交。

401 未登录、403 CSRF 无效、400 参数非法；版本冲突为 HTTP 409，标准响应形状如下（示例年份不涉及其他用户）：

```json
{"code":409,"message":"年度心路已发生变化，请核对后重试","data":{"reason":"YEAR_REFLECTION_CONFLICT","years":[2021]}}
```

years 至少含已检测到的冲突年份，不能承诺一次发现全部并发冲突；不得返回他人行内容。前端保留本次草稿，重新读取提交范围，展示对比后由用户决定重新应用或放弃，不能自动换版本重放。未知 5xx 不伪装 409。

网络中断并不证明服务端没提交：先读回本批年份，值一致才确认已保存；否则提示核对并保留草稿。首批不额外建设通用幂等任务表。保存中冻结编辑和重复提交，避免收到成功响应后清除用户后续修改。

### 16.3 与其他接口及导出的关系

年度资料 PUT/DELETE 不触碰 year_reflection；日记等删除、改期、类型过滤不改变心路。只存在心路的年份不强行改变 §11.2 年度计数/年份返回规则，前端按视口补齐历法节点并独立读取心路；日期定位可访问任意合法年份。

S2 开放真实保存时，`POST /exports` 的 include 同步增加 `yearReflections`，允许它单独导出或与 §13.1 中的类型组合；原有请求继续可用。界面的“全部文字记录”必须选入新类型。包含新类型的文件增加 `yearReflections` 数组，每项含 year/position/note/updatedAt，省略 position=null 的清除行、userId、内部主键和并发版本；未知年份不补0。

新格式的 schemaVersion 相对实际已发布导出格式升级一个版本，并在编码时核对现有值后记录最终字面量；本轮未检查导出实现，不猜测原值。原有请求保持原格式兼容。原有 5000 条/16 MiB 限额、身份隔离、文件响应和“不含媒体原文件”提示仍适用，心路计入记录及字节上限。新增类型保存、导出与契约验证必须同批完成，不承诺自动导入或用户自助恢复。
