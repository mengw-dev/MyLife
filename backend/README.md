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
- Flyway 使用 V1 至 V5。V5 建立时间线日汇总表并回填已有记录。升级已有库前先停止旧版本的写入，待迁移完成后再启动新版本。[日汇总表设计](../docs/implementation/时间线日汇总表.md)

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

暂停应用写入后，备份同一时点的 MySQL 数据库和整个私有媒体目录。恢复演练要使用新库和新目录，逐表比对记录和关系，再比对媒体文件数量与 SHA-256。启动恢复副本后，验证私人照片仍能通过会话读取。文字 JSON 导出用于带走记录，完整恢复依赖数据库及原图备份。
