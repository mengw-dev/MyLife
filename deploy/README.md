# Linux 服务器部署与运维

云服务器部署使用 Linux 上的 Docker Compose。Nginx 提供 Vue 页面和 HTTPS，并将同源 API 转发给单个 Spring Boot 实例。Java 服务和 MySQL 仅在 Compose 网络中访问。数据库、私有照片和证书各自使用持久卷。Windows 本机开发参见 [使用指南](../docs/getting-started.md)。

## 第一次发布

1. 准备已提交的 Git 版本、支持 `--wait` 的 Docker Compose、Python 3.11 及以上和一个域名。将域名指向服务器，对外开放 TCP 80 和 443。
2. 在此目录从 `.env.example` 复制出 `.env`，限制为只有部署用户可读。用提交号作为 `MYLIFE_RELEASE_TAG`，生成独立的 MySQL 管理员密码和应用密码。将 `MYLIFE_SITE_ADDRESS` 设为域名，将 `MYLIFE_BIND_ADDRESS` 设为 `0.0.0.0`，公网部署使用 80 和 443。
3. 注册和体验初始关闭。受控注册需要显式开启并配置 24–128 字符的随机邀请码，维护者通过私下渠道发给内测者。收口注册时关闭开关或轮换码，更新 `.env` 后执行 `docker compose up -d --wait backend` 重建后端，单纯 `restart` 不会应用新的环境变量。开放「大学四年」体验时同时设置 `MYLIFE_TRIAL_ENABLED=true` 和 `MYLIFE_TRIAL_COLLEGE_LIFE_ENABLED=true`。该开关会在库内安装独立虚构资料。
4. 在 `deploy` 下执行以下命令。首次启动的 Nginx 先通过 HTTP 接收证书验证，签发后重启 `web` 加载 HTTPS。将示例域名和邮箱换成实际值。

```bash
docker compose config --quiet
docker compose build --pull
docker compose up -d --wait
docker compose run --rm certbot certonly --webroot -w /var/www/acme \
  --cert-name mylife -d mylife.example.org --email admin@example.org --agree-tos --non-interactive
docker compose restart web
docker compose ps
curl --retry 8 --retry-connrefused --fail --silent --show-error https://mylife.example.org/actuator/health
```

MySQL 默认使用 8.4。已有 MySQL 8.0 数据先在与源相同的大版本恢复和演练，再安排服务端版本升级。镜像源不可达时，可以通过 Compose 中的 `MYLIFE_*_IMAGE` 环境变量切换到可信镜像源。连接 Compose 之外的数据库时保留生产配置的证书和主机名验证，并使用相应 CA。保留每次发布的镜像和对应 Git 提交，便于回退。前后端开发包以 1.0.0 为基线，后端的 SNAPSHOT 表示本地开发构件，不标识具体部署。发布时从干净提交构建，`MYLIFE_RELEASE_TAG` 应为该 Git 提交号。两份生产镜像将它同时写入 `org.opencontainers.image.revision` 标签；排查时比对两端镜像标签和实际部署清单。资料包 `schemaVersion` 独立标识数据格式，不和应用版本绑定。

验收时使用合成账号和照片，在手机宽度下走一遍邀请注册、登录、写日记、上传、查找、完整 ZIP 下载、恢复码重设密码和注销。检查匿名及第二个账号不能读第一账号的记录或照片。确认关闭注册时未登录访问首页跳转至登录页；仅在已开启体验的环境测试示例年鉴。

## HTTPS 续期

Certbot 和 Nginx 共用 ACME 验证目录与证书卷。Nginx 只读证书。续期后向 Nginx 发送重载信号，已有连接可继续处理。项目放在 `/opt/mylife` 时，可使用仓库中的 systemd 定时器。其他部署目录同步调整服务文件的工作路径。启用前按下文“备份、恢复与告警”配置 /etc/mylife/maintenance.env 并安装告警单元。续期命令、Nginx 配置检查或发送重载信号任一步失败都会触发该单元；未配置告警地址时只记录本机日志。定时任务成功不代表线上证书已切换，仍需从外部核对有效期。

```bash
docker compose run --rm certbot renew --dry-run
sudo install -m 0644 systemd/mylife-certificate-renewal.{service,timer} systemd/mylife-alert@.service /etc/systemd/system/
sudo systemctl daemon-reload
sudo systemctl enable --now mylife-certificate-renewal.timer
journalctl -u mylife-certificate-renewal.service
```

升级已有 Caddy 部署时，沿用原 Compose 项目名和数据库、照片卷。为 Nginx 新签发证书，校验 HTTPS 后保留原入口镜像及其证书卷备查。

## 从已有数据库升级

备份数据库和私有媒体，按下节恢复到独立 Compose 项目，先在副本核对 `flyway_schema_history` 的版本、校验和，以及 `pending_media_deletion` 表。

- V5 及更早的数据库按正常顺序升级。
- 曾应用 V7 或更高版本且缺 V6 的数据库需要补这一条已发布的媒体迁移。先检查没有手工创建同名表，也没有其他未处理的旧版本迁移。仅在此次迁移时设置 `MYLIFE_FLYWAY_OUT_OF_ORDER=true`，等待健康检查通过并确认 V6 已登记，然后移除该设置，并执行 `docker compose up -d --wait backend` 让修改生效。遇到手工建表或历史不一致，先在恢复副本核对实际表结构及迁移来源。
- 部署前确认账号能登录、已有日记能打开、照片可鉴权读取、体验模板只包含已核准的专用账号。

升级出错时关闭外部写入。能兼容当前数据库的上一版镜像可按原发布标签启动。涉及不兼容数据库变化时，将升级前的备份恢复到新项目，验收后再切换入口。保留故障环境供定位。

## 备份、恢复与告警

生产单机的恢复目标为最多丢失 24 小时的数据、在 2 小时内恢复服务。启用 Linux 定时任务后，每 12 小时执行一次备份，异地有效备份超过 18 小时时告警。部署时按每日两份、保留 30 天估算容量，再配置保留策略和告警接收人。

使用维护脚本备份同一时点的数据库和私有照片。脚本暂时停止后端并在结束后恢复它，期间前端静态页面可打开。数据库和照片使用快速 gzip 压缩（后端镜像提供 GNU tar 和 gzip），暂停时长仍随数据量增长。停止期间 API 不可用，单机会话也可能失效。将本地备份与异地副本放在受控的加密存储。生产启用前用实际数据规模测量后端暂停、备份发布和完整恢复的总耗时，再确认目标能否达到。

```bash
python3 maintenance.py backup /srv/mylife-backups --offsite /mnt/mylife-offsite --require-mount
python3 maintenance.py restore /srv/mylife-backups/备份目录名
python3 maintenance.py monitor https://你的域名/actuator/health /mnt/mylife-offsite --maximum-age-hours 18
```

监控命令先检查 HTTPS 健康，即使服务不可用也继续检查备份。按 UTC 目录名选取最近的已发布备份，核对发布时间并重算两个包的 SHA-256；完整检查还会读到两个 gzip 文件末尾、核对 mysqldump 用户表建表语句并检查媒体包路径和类型。定时配置每十分钟用 `--metadata-only` 核对时间、文件存在和非空；另一个独立定时器每六小时执行完整校验，异地发布和恢复时也完整校验。轻检不能发现等长损坏；必须同时开启完整校验。手动执行不传轻检标志仍为完整校验。

配置 `--require-mount` 时，先发布本地备份、再检查异地挂载；若未挂载，命令报错并告警，不向同名普通目录写入，不清理旧副本。监控也会先检查服务健康再判断挂载。该选项要求 Linux 的 `/usr/bin/mountpoint`，指定路径必须是挂载点本身。

默认不自动删除旧备份。仅在确认保留策略和恢复演练后，才在定时任务环境中设置正整数 `MYLIFE_BACKUP_RETENTION_DAYS=30`（示例）。单次命令可用 `--retention-days 30` 覆盖。新备份、配置的副本及后端恢复全部成功后，才清理超期且结构完整的快照。备份保留与用户注销是两件事；明确向用户告知本站实际保留策略，定期监测剩余空间。

恢复只接收维护者生成的可信备份。脚本在本地发布前检查归档结构，恢复前核对 SHA-256 和归档结构，再创建新的 Compose 项目和数据卷。导入后先确认可查询用户表和 Flyway 历史表，再还原媒体。文件校验不代表 SQL 可执行、记录完整或照片引用有效，仍需独立恢复演练。输出恢复项目名后，通过 `docker compose -p 恢复项目名 up -d --wait backend` 验证恢复副本，保持它的端口与公网隔离。要用浏览器检查恢复副本时，可另建只绑定回环地址的入口。比对各类记录和关联、使用原账号读照片，并核对原图 SHA-256。恢复演练通过之前保留来源备份。

推荐用 systemd 单元执行备份。单元默认限时 30 分钟（含复制与校验），应根据演练耗时调整 `TimeoutStartSec`。脚本在暂停已运行的后端前记录容器 ID，启动并等待健康后移除标记。如备份进程超时、被杀或首次重启失败，`ExecStopPost` 仅尝试恢复同一容器，不启动原本就停机的后端。不能据此认为备份成功；失败仍需看日志、核对健康状态及上一次有效副本。不要在备份期间变更容器或并发运行手动备份。直接运行 Python 命令没有 systemd 兜底；主机重启、Docker 不可用等情况也须人工确认后端和备份状态。

仓库附带 [systemd 定时任务](systemd)。默认在服务器时区的 03:30 和 15:30 备份，每十分钟检查 HTTPS 和异地副本是否过期。此方案按项目位于 `/opt/mylife` 编写，其他路径可调整服务文件。将 `maintenance.env.example` 配置为服务器的 `/etc/mylife/maintenance.env`，限制为部署管理员可读。设置加密存储挂载点、健康检查 URL 和告警入口。`MYLIFE_MAXIMUM_BACKUP_AGE_HOURS` 可调整告警阈值。定时任务在挂载缺失时失败并触发告警。告警入口接收 JSON 文本消息，未配置时失败记入系统日志。先启动一次备份并检查日志，再开启三个定时器。

```bash
sudo install -m 0644 systemd/*.service systemd/*.timer /etc/systemd/system/
sudo systemctl daemon-reload
sudo systemctl start mylife-backup.service
sudo systemctl enable --now mylife-backup.timer mylife-monitor.timer mylife-verify-backup.timer
journalctl -u mylife-backup.service -u mylife-monitor.service -u mylife-verify-backup.service
```

有现成监控时也可直接调度监测命令，按非零退出码通知值守人员。建议从服务器之外检查域名可达性。健康检查覆盖数据库和照片卷剩余空间，照片卷低于 512 MiB 时报告不可用。照图库清理失败可在 `docker compose logs backend` 中按「媒体文件待清理」追踪，数据库继续持有待处理任务。后台备份恢复适合实例故障，用户可通过完整 ZIP 带走数据，也可保留已有文字 JSON。

## 私有照片对账

在运行中的 Compose 实例上，从 `deploy` 目录执行 `python3 maintenance.py audit-media`。命令只查询数据库和扫描照片卷中的普通文件，可以在线运行。默认宽限期为 24 小时，可用 `--grace-hours 48` 调整。它会完整遍历照片目录，适合上传异常、恢复演练后或低峰期运行。

JSON 报告中，`missingOriginals` 列出数据库仍登记、存储中却缺失的原图。`unregisteredFiles` 列出超过宽限期且未登记的文件。`filesWithinGracePeriod` 是暂缓判断的文件数。`pendingDeletionConflicts` 列出扫描前后都同时登记为原图和待删除的键，需要优先复核。正常待删除项交给现有任务处理。报告仅供维护者使用，复核期间保留原文件。

以下示例要求运行脚本的主机能直接访问目标私有桶。双实例演练的 SeaweedFS 默认只在 Compose 内网开放，主机不能直接使用容器服务名；应在能同时连接该对象存储和目标 Compose 项目的受控运维环境中运行，不能把未配置地址的示例当作本机演练命令。使用兼容 S3 的私有桶时，在运维 Python 环境安装 `boto3`，用凭证链配置该桶的只读清单权限。从 `deploy` 执行下列命令，并选用对应部署的 Compose 文件和环境文件。提供商需要自定义地址或路径式寻址时，分别指定 `--s3-endpoint` 和 `--s3-path-style`。

```bash
python3 maintenance.py --env-file .env audit-media --compose-file compose.cluster.yaml --s3-bucket mylife-private \
  --s3-endpoint https://s3.example.org --s3-path-style
```

S3 对账遍历对象清单，排除专用于 ZIP 的 `_exports/`。扫描前后各读取一次原图与待删除队列，用于识别扫描期间并行完成的上传或删除。发现差异返回 2，数据库或存储清单无法完整读取时返回 1。恢复后另从应用下载已知原图，按备份前的 SHA-256 校验内容。

## 请求与归档任务排查

项目镜像中的 HTTP 重定向、HTTPS 入口和集群入口统一使用精简的 Nginx 访问日志，只记录时间、请求方法、状态、响应体字节数、耗时和响应中的请求 ID，不记录请求路径、查询参数和来源地址。Nginx 错误日志及外部代理不受此格式控制，仍应限制其访问和保留期限。

API 响应的 `X-Request-Id` 对应一条 `api_request` 日志，含实例标识、请求方法、路由模板、HTTP 状态和毫秒耗时。`MYLIFE_INSTANCE_ID` 用于标识当前实例。日志记录路由模板，保留日记正文、查询参数和凭据在业务处理范围内。用响应中的请求 ID 在 `docker compose logs` 查找对应行。后台归档使用共享 MySQL 时，用以下只读查询查看积压数和最早更新时间。

```sql
SELECT status, COUNT(*) AS job_count, MIN(updated_at) AS oldest_updated_at
FROM account_archive_job
WHERE status IN ('queued', 'running')
GROUP BY status;
```

最近成功备份时间从 `maintenance.py monitor` 的校验通过记录取得。使用本地卷时查看卷所在文件系统的可用空间，使用托管对象存储时查看提供商容量和配额指标。

退出码 0 表示本次未发现差异，2 表示有差异需复核，1 表示执行失败、未取得完整报告。

参考 [Compose 服务启动顺序](https://docs.docker.com/compose/how-tos/startup-order)、[Certbot Webroot 与证书续期](https://eff-certbot.readthedocs.io/en/stable/using.html) 和 [MySQL 备份选项](https://dev.mysql.com/doc/refman/8.0/en/mysqldump.html)。

## 双实例验收入口

双实例使用独立的 Compose 文件。启动、验收、照片切换与回退见 [双实例验收](CLUSTER.md)。
