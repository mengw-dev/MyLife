# 双实例验收

从仓库根目录执行以下命令。验收项目名为 `mylife-cluster-test`，使用独立的 MySQL、Redis 和 SeaweedFS 数据卷。SeaweedFS 启动时创建私有 S3 桶。三个入口只监听本机回环地址。

```powershell
docker compose -f deploy/compose.cluster.yaml up -d --build --wait
python deploy/smoke_cluster.py
```

| 入口 | 用途 |
| --- | --- |
| http://127.0.0.1:18080 | Nginx 主入口，轮询 A/B，避开连接失败的实例 |
| http://127.0.0.1:18081 | 强制请求后端 A |
| http://127.0.0.1:18082 | 强制请求后端 B |

脚本核对 Nginx 主入口向 A/B 分发流量，再用新建的测试账号和图片核对登录、原图隔离、日记创建幂等和共享登录限流。随后撤销一个会话、提交 ZIP 任务并停止 A，在 B 下载同一个任务的 ZIP，逐项核对日记、照片关联、原图和 SHA-256，最后恢复 A 并等待健康检查通过。此处只验证停 A 后能从 B 取回同一任务的完整结果；任务可能在停机前就已完成，不能据此判断生成节点或证明执行中的任务已被接管。

```powershell
docker compose -f deploy/compose.cluster.yaml logs --tail 80 backend-a backend-b web
docker compose -f deploy/compose.cluster.yaml stop
```

### 已领取任务和滚动替换

1. 在独立测试栈创建带原图的日记。短暂暂停 B 和对象存储，从 A 提交 ZIP 任务，此时只有 A 能领取任务。看到 `running` 后，记录任务 ID 与数据库中的 `run_token`，强制终止 A，然后恢复对象存储和 B。确认同一任务 ID 在 B 就绪、`run_token` 已更换，并从 B 下载并核对 ZIP。完成后恢复 A、B 和对象存储的正常状态。
2. 开始循环请求主入口，读取日记详情并反复使用同一个 `Idempotency-Key` 提交原始日记请求。记录请求错误、返回 ID 和 `X-MyLife-Upstream`。该响应头记录实际访问的上游地址，可用定向入口标识 A/B。连接中断时用同一个请求体和幂等键重试。
3. 摘除待替换实例时，在 `deploy/nginx/cluster.conf` 的临时副本中将 `upstream mylife_backend` 下对应的 `server` 行加上 `down`。将临时副本通过 `docker compose -f deploy/compose.cluster.yaml cp <临时配置> web:/etc/nginx/conf.d/cluster.conf` 写入验收容器。运行 `docker compose -f deploy/compose.cluster.yaml exec -T web nginx -t` 后，再将末尾命令替换为 `nginx -s reload`。
4. 逐台运行 `docker compose -f deploy/compose.cluster.yaml up -d --no-deps --no-build --force-recreate --wait backend-a`。该实例健康后，复制仓库原配置到容器，校验并重载。替换 B 时按相同步骤摘除 B。最后核对 A/B 均重新收到请求且只保存了一条日记。

## 部署参数

后端构建使用 Maven 的 `cluster` 配置。两个实例均启用 `MYLIFE_CLUSTER_ENABLED`，连接同一个 MySQL、Redis 和私有 S3 桶。Redis 环境需要启用会话过期事件。实例共用 `SPRING_SESSION_REDIS_NAMESPACE` 和 `MYLIFE_REDIS_PREFIX`，测试与生产应各用自己的命名空间。对象存储使用 AWS SDK 凭据链，验收环境以本地容器凭据配置；正式部署用私有桶、受限凭据及 TLS。

Nginx 验收配置含两个定向上游端口，利用 Docker DNS 跟踪容器重建后的地址。运行期根据连接和代理请求失败避开故障实例，启动及滚动替换使用 Compose 健康检查。登录 Cookie 在验收栈允许 HTTP，生产入口使用 HTTPS 和 Secure Cookie。

## 照片切换和回退

从目录迁移到对象存储时先取得数据库和照片的一致备份。在空的私有桶按 `media_file.storage_key` 原样复制每张原图，对下载后的样本及全量校验程序使用 `media_file.sha256` 和 `size_bytes` 核对实际字节。先在恢复副本打开旧照片、生成缩略图并导出 ZIP，再安排切换。切换前暂停媒体写入，补齐备份后产生的原图；切换后如需退回本地目录，先将新增对象同步并校验到该目录。

切换和回退都保持原存储键、业务 ID 及日记关联。检查回退期间流量只进入已恢复本地卷的实例。生产按使用者确认的目标进行恢复验收，实测过程见 [存储切换与备份目标](../docs/implementation/2026-12-10-存储切换与备份目标.md)。

后台 ZIP 的临时产物位于 `_exports/` 前缀，可用更长的桶生命周期规则补充清理极端中断留下的孤立产物。完成后的下载有效期为 24 小时。

### SeaweedFS 验收卷的恢复

1. 在测试集群停止两个后端，用 MySQL `mysqldump --single-transaction --quick --no-tablespaces --set-gtid-purged=OFF` 导出当前数据库。停止 `objects` 后，将其 `/data` 命名卷只读挂载到一次性容器中，执行 `tar -C /data -czf - .`。保存数据库和照片归档各自的 SHA-256，随后恢复来源服务。
2. 使用新的 Compose 项目名和仅回环可达的新端口。启动目标 MySQL、创建但先不启动 `objects`。校验备份后载入 SQL，再把归档解到新项目的 `seaweed-data` 卷。目标 SeaweedFS 使用与源一致的镜像版本和桶配置。
3. 启动目标栈，通过定向端口在 A 登录、从 B 打开已知日记和原图，核对内容、照片关联和原图 SHA-256。为新 Redis 正常建立会话。

要发布新版本，先保留兼容旧程序的数据库迁移，再逐个将实例从代理流量中摘除、更新和恢复。观察错误响应与实际停顿，必要时切回上一镜像。此验收栈的 MySQL、Redis、SeaweedFS 和代理各只有一个容器。
