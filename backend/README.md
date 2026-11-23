# MyLife 后端

Java 21、Spring Boot 3、Spring Security、MyBatis-Plus、MySQL 8 与 Flyway。日记、学习、事件、年度资料和媒体沿用业务模块。时间线模块从三类业务记录读取聚合、摘要和分页。JSON 导出复用已有业务查询和字段映射。

启动参数和本机账号准备见 [项目首页](../README.md)。开发数据库账号通过 `DB_USERNAME` 和 `DB_PASSWORD` 注入。可用 `DB_HOST`、`DB_PORT` 和 `DB_NAME` 调整连接，开发 HTTP 默认绑定本机。

## 接口与存储

- [API 契约](../docs/02-API接口文档.md) 记录认证、时间线分页和导出字段。
- 私有记录、文件读取和导出都需要 Session。写操作携带 CSRF Token。媒体原图按归属读取并返回禁止缓存的响应。
- 媒体目录可通过 `MYLIFE_UPLOAD_DIR` 设置，默认位于进程工作目录下的 `uploads`。部署时将它放在私有路径。
- 上传上限为单张 10 MiB、2000 万像素，每账号 256 MiB。容量可通过 `MYLIFE_MEDIA_QUOTA_BYTES` 调整。实际支持 JPEG、PNG、GIF、WebP。
- Flyway 使用 V1 至 V4。V4 删除内容标签及其关联表，业务内容和照片关联继续保留。时间线沿用用户和业务日期索引。

## 测试

使用仅供测试的 MySQL 实例或独立数据库和受限账号。数据库名须为 `mylife_test` 或 `mylife_test_*`，连接到本机。集成测试会清理该库的业务表，并使用每次运行独立的媒体目录。

```powershell
$env:MYLIFE_TEST_DB_URL = 'jdbc:mysql://127.0.0.1:3306/mylife_test_local'
$env:MYLIFE_TEST_DB_USERNAME = Read-Host '隔离测试库用户名'
$env:MYLIFE_TEST_DB_PASSWORD = Read-Host '隔离测试库密码' -MaskInput
.\mvnw.cmd verify
```

测试覆盖业务增改删查、认证、权限、时间线聚合和分页、照片引用竞争、上传回滚与导出。测试和恢复证据见 [交付记录](../docs/implementation/首版改造交付记录.md)。

## 运维备份

暂停应用写入后，备份同一时点的 MySQL 数据库和整个私有媒体目录。恢复演练要使用新库和新目录，逐表比对记录和关系，再比对媒体文件数量与 SHA-256。启动恢复副本后，验证私人照片仍能通过会话读取。文字 JSON 导出用于带走记录，完整恢复依赖数据库及原图备份。
