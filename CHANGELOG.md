# 更新日志

本文件记录 [mugsun-cloud](https://github.com/mugsun/mugsun-cloud) 的重要变更，格式参考
[Keep a Changelog](https://keepachangelog.com/zh-CN/1.1.0/)。

## [Unreleased]

### 不兼容变更

- 升级到 Spring Boot 4.1.3，和 mugsun-boot、mugsun-core 一起升
  - Spring Cloud 2025.1.5，网关是 Spring Cloud Gateway 5.0.5
  - Spring Cloud Alibaba 2025.1.0.0，Nacos 客户端 3.1.1，服务端仍是 3.0.3
  - 监控中心的 Spring Boot Admin 4.1.5；JDK 仍是 21
  - mugsun-core 换成 `0.3.0`，镜像要重新构建
  - JSON 这一步仍用 Jackson 2，接口返回不变；网关单独引 `spring-boot-jackson2`
  - 已有配置项的名字都没变，Nacos 里的配置和环境变量不用改
  - 第三方库的版本重新和单体版的包对齐，改了三处：
  - `commons-logging` 改由 Spring Boot 管（1.3.6），父 pom 删掉同名的属性
  - Spring Cloud 新管起来的 okhttp、bouncycastle 定回单体版包里的版本
  - ai 服务的 asm 9.7.1 → 9.11.1

### 新增

- 服务之间的内部调用带上 W3C `traceparent`（不进签名）：trace-id 沿用当前请求编号
  （32 位十六进制，大写和连字符会先规范化），parent-id 是本服务当前 span。
  编号对不上规范时另起一条，不把原值写进这个头。`X-Trace-Id` 仍按原规则单独带
- 网关限流可切到 Redis 异步令牌桶（`rate-limit-store=REDIS`）。默认仍是各实例内存桶；
  地址写错拒绝启动，连不上或超时则这一次改用本地桶，不因此起不来
- 业务服务可按域使用独立物理库。工作台、报表和审批流经系统分析端口查 system，
  分库后不再跨库查用户、部门和表单
- 新增 `mugsun-cloud-user-api` 并实现公共层零 Mapper 零实体，补齐 `@Translate` 批量回显
  - 新增 `OrgDirectoryPort`（只读组织与用户目录）和 `AuthAccountPort`（认证账号读写）
    的远程实现与 `system` 内部端点，`system` 服务内本地实现自动让位、零回环
  - 移除 `mugsun-cloud-common` 最后 4 个 Mapper 与 5 个实体（累计 28 → 0），并新增
    `CommonLayerPurityTest` 在 CI 阶段守卫公共层零 Mapper、零 `@Table` 实体、零跨库
    `extras`
  - 新增声明式 `@Translate` 批量回显注解与 `BatchTranslator` /
    `TranslateResponseBodyAdvice`，整页一次聚合批量查询消除 N+1 远程调用
- 完成小域 SPI 抽离并清除全部跨库 `extras` 临时拷贝
  - 站内信、菜单校验、客户端策略、反馈附件、用户头像、邮件发送改为 `scope-api`
    远程端口，附件表与服务收归 `mugsun-cloud-resource` 并新增 `resource-api`
    的 `AttachPort` 远程客户端
  - 租户清理 AI 密钥与 OAuth 客户端改为 `/inner/ai/tenant/purge` 和
    `/inner/auth/oauth/tenant/*` 内部接口，彻底删除全部 3 处数据库 `extras`
  - 公共层再移除 7 个 Mapper 与 8 个实体（公共层 Mapper 11 → 4，累计 -86%）
- 新增 `mugsun-cloud-scope-api` 并完成七类核心治理端口解耦
  - RBAC 权限、数据权限、接口权限、租户与套餐、系统参数、密码策略、租户独立数据源
    全部改为 SPI + `system` 服务内部端点，非 `system` 服务自动注入远程实现（含短缓存
    与 `SharedStateListener` 集群联动失效），`system` 服务本地实现零回环自动让位
  - 公共层再移除 10 个核心治理 Mapper 与 10 个实体（公共层 Mapper 21 → 11，累计 -61%）
- 新增 `mugsun-cloud-log-api` 并完成六类日志写入与清理收归 `mugsun-cloud-log`
  - 各业务服务通过有界虚拟线程异步投递日志到日志服务，消除跨服务日志写锁竞争
  - 日志服务本地实现自动让位，零本机 HTTP 回环；公共层移除 6 个日志 Mapper 与
    `BizCustomerMapper`、`LocalFileAccessFilter`（公共层 Mapper 28 → 21）
- 工程骨架：父 pom、公共层、system 服务、网关，版本与 mugsun-boot 对齐
- 同步脚本 `scripts/sync_from_boot.py`：业务代码从 mugsun-boot 原样复制
  - 同步来的代码放在各模块的 `src/boot`，来源提交记在 `boot-sync.lock.json`
  - 公共层和 system 的划分规则在 `scripts/sync-rules.json`
  - `--locked --check` 检查 `src/boot` 有没有被手改
- system 服务：`mugsun-boot-core` 的全部功能，注册到 Nacos，端口 8101
- 网关：端口 8080，路径不改写，按服务名转发，支持 WebSocket
  - 按可信代理计算客户端地址并重写转发头，客户端带来的转发头一律删掉
  - 拦下 `/inner` 开头的内部接口路径
  - 跨域只由网关应答，规则与 mugsun-boot 一致
  - 转发失败按统一格式返回 502、503、504
  - 连不上选中的实例时换一个实例再转发一次；请求已经发给实例的不重发，连接断了返回 502
  - 自己的健康检查在 `/_gateway/health`，`/actuator` 转给后端服务
  - 给每个请求定一个请求编号，经 `X-Trace-Id` 传给服务并写进响应头
  - 访问日志：每个请求一行，写明状态码、耗时和转给了哪个实例，不记查询串
  - `MUGSUN_GATEWAY_ACCESS_LOG` 可以改成只记 5xx、转发出错和慢请求，或者不记
  - 可以按客户端地址限制转发：黑名单、白名单、只对指定地址开放的路径，默认不限制
  - 上面这几项写错时网关拒绝启动；路径换个写法（编码、大小写、分号参数）绕不过去
  - 动态路由：打开后网关另外从 Nacos 的一份配置里读路由，改了不用重启，默认不开
  - 动态路由写错时整份不采用，继续用原来的；只能转给注册中心里的服务，只能改路径
  - 动态路由每收到一份改过的配置都记一行日志，路由没变也记，改动送没送到看得出来
  - 限流：按客户端地址数请求，超过限额的不转发，返回 429 和 `Retry-After`，默认不限流
  - 个别路径可以单独定限额或不限流；计数在每个网关实例的内存里，网关不用连 Redis
  - 网关的包里多一个库 `bucket4j_jdk17-core`（令牌桶），各服务本来就在用，版本相同
- gis 服务：`mugsun-boot-gis` 的全部功能，端口 8102，可以不部署
  - 网关把 `/system/gis/**` 转给它，没部署时这些接口返回 503
  - system 按注册中心里有没有 gis 实例决定 GIS 菜单显不显示
  - 系统参数 `gis.module.enabled` 可以不停服务关掉 GIS
- track 服务：对应 `mugsun-boot-track`（埋点分析），端口 8103，可以不部署
  - 网关把 `/track/**` 和 `/system/track/**` 转给它，没部署时返回 503
  - system 按注册中心里有没有 track 实例决定埋点分析菜单显不显示
  - 埋点库 `mugsun_track` 由 track 自己建库和迁移
  - 告警站内信写主库，实时推送经 Redis 由 system 投递，推送方式固定为 redis
  - 校验文件地址签名的过滤器划进公共层，各服务端口上的 `/file/**` 都有防护
  - 文件类型识别的配置 `FileStorageTikaConfig` 单独拷给 track，和单体版用同一份
  - PowerJob 执行器只在 system 上启动，埋点的三个 PowerJob 处理器用不了
- ai 服务：对应 `mugsun-boot-ai`（AI 模块），端口 8104，可以不部署
  - 网关把 `/system/ai/**` 和 `/v1/**` 转给它，没部署时返回 503
  - system 按注册中心里有没有 ai 实例决定 AI 菜单显不显示
  - 系统参数 `ai.module.enabled` 可以不停服务关掉 AI
  - 删租户时由 system 清掉这个租户的 AI 密钥，不依赖 ai 服务在线
  - 审批流的 AI 预审节点暂不支持：要走到它的操作在写库之前被拒绝
- 服务之间的调用：各服务在自己的端口上开 `/inner` 内部接口，网关不转发
  - 用共享密钥 `MUGSUN_INNER_SECRET` 签名，带时间和随机串防重放，响应也签名
  - 只带租户，不带用户令牌；没配密钥时内部调用停用，服务照常启动
  - AI 问图层、解读埋点数据：ai 向 gis、track 取库里的实数
  - 埋点「问数据」：track 请 ai 用大模型解析提问，ai 不在时按规则解析
  - 代码生成的建模草稿：system 请 ai 用大模型出，ai 不在时按规则生成
  - 熔断：接连失败 3 次后 10 秒内不再调它，到点放一个请求去试，通了自动恢复
  - 熔断按实例、接口、租户分开记，一个租户自己的故障不连累别的租户
  - 每个内部接口同时最多处理 6 个请求（ai 是 64），满了排队 2 秒，再不行回「忙」
  - 名额按租户分：同一个租户最多占 5 个（ai 是 48），一个租户占不满一个接口
  - 对方回「忙」时换一个实例再试，都忙就提示「服务正忙，请稍后再试」
  - 调用方不等了，对方为这次调用经 MyBatis 发出的查询也停下，连接还回去
  - 五个配置项和实测的效果见部署文档第 4 节「对方出了问题时的三道保护」
- 灰度发布：新版本的实例和老版本一起跑，网关按规则分一部分请求给它
  - 实例配 `MUGSUN_LANE` 成为灰度实例，标记登记在 Nacos 的实例元数据里
  - 没有标记的请求只发给正式实例；有标记的先发给同标记的实例，没有就发给正式实例
  - 规则写在 Nacos 的配置 `mugsun-gateway-lanes.yaml` 里，改了马上生效，不用重启网关
  - 可以按客户端地址点名、按访问的域名、按比例；比例按地址抽，同一个地址结果不变
  - 规则里写明的地址可以用请求头 `X-Mugsun-Lane` 自己指定，别处带来的一律删掉
  - 服务之间的调用带着同一个标记，对方的实例按同样的规则挑
  - 规则写错时整份不采用，继续用原来的；删掉规则，所有请求回到正式实例
  - 一个服务只剩灰度实例时，没有标记的请求返回 503，不会发给灰度实例
  - 网关的访问日志多一项 `lane`：有没有标记，最后是不是灰度实例处理的
  - `MUGSUN_GATEWAY_LANES` 写 `true` 让网关读规则，默认不读；一键部署的编排没有接上
  - 配法、实测的效果和要注意的地方见部署文档第 10 节「灰度发布」
- 配置中心：网关和四个服务启动时到 Nacos 读配置项，用的是 Nacos Config
  - 每个应用读四份：`mugsun.yaml`、`<服务名>.yaml`，再加带环境名的各一份，都可以不建
  - 配置项都可以放进去，数据库连接也可以；Nacos 里的值盖过包里各环境的配置文件
  - 命令行参数、名字和配置项对得上的环境变量比 Nacos 优先，空的变量也算
  - 口令和密钥不要放进去：Nacos 里、各实例本地的缓存里都是明文
  - 运行中改了，各实例约 0.2 秒收到；马上生效的只有日志级别这一类，其余要重启
  - `MUGSUN_CONFIG_CENTER` 写 `false` 关掉：不到 Nacos 读配置，默认开着
  - 接入 Nacos 的账号要有所在命名空间下配置的只读权限，不要给写权限
  - 读哪几份、谁盖过谁、写错了会怎样、实测过什么，见部署文档第 17 节
- 多个服务共用一个库的处理
  - 主库迁移和初始数据只由 system 执行，其它服务不跑 Flyway，要先启动 system
  - 数据权限规则、接口权限、租户数据源改了以后，约 1 秒在所有实例上生效，停用租户、改套餐也一样
  - 保存的实例改 Redis 里的版本值，各实例每秒读一次，变了就从库里重新加载，并清掉缓存的租户和套餐
  - 版本没变也每 30 秒重新加载一次，Redis 连不上或直接改库时靠它兜底
  - 每个服务的每个实例启动时到 Redis 领一个机器号（2 到 99），程序生成的主键不会和别的实例相同
  - 号的登记 3 分钟过期、每 30 秒续期，正常停止时归还；领不到时用 1 号照常启动
  - 过期时间用 `mugsun.cloud.machine-number.ttl` 调，`mugsun.cloud.machine-number.enabled` 设成 `false` 可以关掉
- system 可以部署多个实例
  - 启动时的数据库迁移靠数据库里的一把锁排队，一次一个实例
  - 启动时改表、写初始数据的那一段靠 Redis 里的一把锁排队，一次一个实例
  - 字典缓存改成 30 秒过期，别的实例最长 30 秒后读到改过的字典
  - 一键部署用 `MUGSUN_SYSTEM_REPLICAS` 设实例数，默认 1
  - 一键自检默认起两个 system 实例，检查各实例领到的机器号不同、从空库一起启动都没有重启过、实例之间一致、正常停掉一个的过程中经网关的访问没有失败
- 四个服务正常停止时不丢请求：先从 Nacos 注销，照常应答 8 秒再开始停
  - 这 8 秒用 `mugsun.cloud.shutdown.deregister-wait` 调，`dev` 环境下是 0
- 同步脚本支持可选模块：整个模块对应一个服务，并检查它只引用公共层的类
- 本地开发用的 Nacos：`deploy/dev/nacos.sh`，密钥首次启动时随机生成
- 文档：`docs/sync-from-boot.md`、`docs/deployment.md`
- 比对脚本 `scripts/compare_libs.py`：比较各服务的包和单体版的包里第三方库的版本
- Docker 镜像 `deploy/docker/Dockerfile`：一个文件构建网关和四个服务的镜像
  - 基础镜像固定摘要，非 root 运行，默认 prod 配置，自带健康检查
  - 口令和密钥用环境变量给，或者写在 `MUGSUN_ENV_FILE` 指的文件里
- 一条命令起全套 `deploy/docker/docker-compose.yml`，只需要 Docker
  - 含 PostgreSQL、Redis、Nacos、网关、四个服务和管理后台
  - 口令和密钥首次启动时随机生成，按使用方分卷，不进环境变量和日志
  - 对外只有管理后台一个端口，默认只绑 127.0.0.1
  - Nacos 打开鉴权，接入账号只能注册和查询服务、读配置，不能改配置
  - 配置中心默认开着；存取配置用 `nacos-init config put`、`get`、`list`、`delete`
  - 存进去的配置在 `nacos-data` 卷里；换网段要删这个卷，先导出、后存回
  - 网关的开关从配置中心改不了（变量都传进了容器），只能在 `.env` 里改
  - 容器之间按固定地址连接；停止时等进程自己收尾，不被强杀
  - 机器重启后各容器先后顺序不定，整套也能自己恢复
  - 出网经过 fake-ip 代理的机器，可以打开开关让 gis 取到底图瓦片（默认关）
  - 网关的访问日志、黑白名单、不对外开放的路径和限流可以在 `.env` 里配
  - Docker Desktop 上网关拿不到客户端真实的地址，按地址的开关分不出谁是谁
- 一键自检 `deploy/docker/smoke.sh`：从零起整套，检查部署约定和主要功能
  - 检查网关的开关都传进了容器，不对外开放的路径和限流在起作用
  - 检查每个实例启动时都到配置中心读了配置，运行中存进去的每个实例都收到
  - 检查数据库连接放进配置中心以后，重启前不变，重启后用的是配置中心里的
  - 检查把 Nacos 的容器删掉重建以后，存过的配置还在，再改的每个实例都收到
  - 整机重启那一步报出停止用时、停得最慢的容器和各服务被重新拉起的次数
  - 逐个请求全部接口：要登录的不登录都返回 401，网关都转给了有这个接口的服务
  - 不用登录的接口钉在 `public-endpoints.txt` 里：多一个、少一个，自检都不通过
  - 没分配角色的账号进得去的接口钉在 `roleless-endpoints.txt` 里，规则同上
  - 检查接口文档默认不提供：经管理后台取不到，直连每个服务也取不到
- 同步脚本支持单独同步文件：建库、生成密钥等部署脚本从 mugsun-boot 同步
- 监控中心 `mugsun-cloud-ops/mugsun-cloud-admin`：一个页面看各实例在不在线
  - 基于 Spring Boot Admin，端口 8200，从 Nacos 找实例，直接请求健康检查
  - 登录账号写在配置里，默认值是公开的，给别的机器访问之前要改
  - 一条命令起全套时一起启动，端口默认只绑本机
  - 四个服务的监控接口全部打开给它看，页面上有内存、线程、日志级别等
  - 监控接口只对内网直连服务端口的请求全部开放，经网关来的和以前一样
  - 实例上线、掉线可以往钉钉群发消息，默认不发，没有拿真的钉钉群试过
  - 只验证了它自己能启动和登录，各实例显示得对不对还没有在整套环境里测
- 日志服务 `mugsun-cloud-ops/mugsun-cloud-log`：端口 8105，对应 BladeX 的 blade-log
  - 六类日志的查询和处理接口从 system 搬到这里，路径不变，网关按路径转发
  - 日志仍由产生它的服务直接写主库，不经过日志服务
  - gis、track、ai 出错现在也记进错误日志，以前只有 system 记
  - 同步规则新增 `core.services`：把 core 里的一部分类从 system 分给别的服务
  - 本地整套起来实测过：能启动，登录后经网关查到了刚才的登录日志
- 清单 `docs/boot-vs-cloud.md`：单体版和微服务版代码不一样的地方
  - 由 `scripts/boot_cloud_diff.py` 生成，`--check` 在漏记或过期时不通过
  - 现在有：同一个接口两边各有一个实现的 8 处，业务做法不同的 2 处
- 报表服务 `mugsun-cloud-ops/mugsun-cloud-report`：端口 8106，对应 BladeX 的 blade-report
  - 报表的定义和预览接口从 system 搬到这里，路径不变，网关按路径转发
  - 本地整套起来实测过：能启动，登录后经网关查报表列表正常
- 代码生成服务 `mugsun-cloud-ops/mugsun-cloud-develop`：端口 8107
  - 对应 BladeX 的 blade-develop；代码生成、数据建模、在线表单从 system 搬来，路径不变
  - 生成代码用的模板、请 ai 服务出建模草稿的转发类跟着搬到这个服务
  - 同步规则：分服务可以写整个包，资源文件也可以跟着分过去
  - 本地整套起来实测过：能启动，登录后经网关查数据源列表正常
- 定时任务服务 `mugsun-cloud-ops/mugsun-cloud-job`：端口 8108，对应 BladeX 的 blade-job
  - 定时任务和调度中心的管理接口、三个任务处理器从 system 搬到这里，路径不变
  - PowerJob 执行器改为只在这个服务上启动，system 不再带 PowerJob
  - 按保留期清理日志也搬到这个服务：它没在运行时到期的日志不会被清理
  - 本地整套起来实测过：能启动，登录后经网关查调度中心列表正常
  - 还没有接过真的调度中心
- 文件和短信服务 `mugsun-cloud-ops/mugsun-cloud-resource`：端口 8109，对应 BladeX 的
  blade-resource
  - 文件、存储配置、短信配置、头像、富文本图片、反馈附件的接口从 system 搬到这里
  - 接口路径不变；经网关访问的 `/file/**` 改为转给这个服务
  - 文件存储和短信的组件只在这个服务里，system 不再带；文件卷改挂到这个服务
  - 登录验证码、双因子、短信通知经内部接口调这个服务，它没在运行时短信发不出去
  - 新增 `mugsun-cloud-ops-api`：服务给别的服务调用的那一层，对应 blade-ops-api
  - 发短信从此要配内部调用的密钥 `MUGSUN_INNER_SECRET`，没配时短信发不出去
  - 本地整套起来实测过：能启动，登录后经网关查文件列表正常
  - 还没有真的传过文件、发过短信
- 审批流服务 `mugsun-cloud-ops/mugsun-cloud-flow`：端口 8110，对应 BladeX 的
  blade-flow
  - 流程设计、发起、待办、办理和手机端待办的接口从 system 搬到这里，路径不变
  - 流程引擎 warm-flow 只在这个服务里，system 不再带
  - 新增 `mugsun-cloud-flow-api`：手机端首页留在 system，经它到这个服务取待办
  - 它没在运行时审批相关的页面用不了，手机端首页提示待办暂时取不到
  - AI 预审节点仍然不能用，拦它的两个类跟着流程引擎搬到这个服务
  - 本地整套起来实测过：能启动，登录后经网关查待办列表正常
  - 还没有真的发起、办理过流程
- 工作台服务 `mugsun-cloud-service/mugsun-cloud-desk`：端口 8111，对应 BladeX 的
  blade-desk
  - 通知公告、首页工作台和手机端公告的接口从 system 搬到这里，路径不变
  - 公告的实体和 Mapper 跟着搬过来，system 不再带
  - 新增 `mugsun-cloud-service-api/mugsun-cloud-desk-api`，对应
    blade-desk-api：手机端首页和全局搜索留在 system，经它到这个服务取公告
  - 它没在运行时首页工作台和公告页面打不开，手机端首页提示公告暂时取不到
  - BladeX 的 desk 里的请假示例不搬：这边请假是审批流服务里的一个流程定义
  - 本地整套起来实测过：能启动，登录后经网关查公告列表正常
  - 还没有真的发过公告
- 同步规则有两处改动，说明在 `docs/sync-from-boot.md`
  - 整包分给一个服务时，包里用类名分给别的服务的类不算在内
  - `extras` 里单独拷给另一边的类，检查互相引用时算那一边也有
- 登录服务 `mugsun-cloud-auth`：端口 8100，对应 BladeX 最外层的 blade-auth
  - 登录、注册、找回密码、验证码、第三方账号登录、在线用户从 system 搬到这里
  - 开放授权（OAuth2）和手机端的登录也搬过来；路径不变，登录校验的代码没有改
  - 发邮件的类两边各带一份：找回密码和两步验证的邮件由登录服务自己发
  - OAuth 应用和令牌的类 system 也留一份：删租户时要清掉它的应用和令牌
  - 判断 GIS、埋点、AI 在不在的类和配置挪到公共层，system 和登录服务都用
  - 它没在运行时没法新登录，刷新页面取不到登录信息；已经打开的页面照常用
  - 本地整套起来实测过：经网关取验证码、登录、改口令、重新登录都正常
  - 短信登录、第三方账号登录、两步验证、开放授权还没有测
- 本地开发一条命令起整套：`./dev.sh up`，只需要 JDK 21 和 Docker
  - 依赖用 `deploy/dev/docker-compose.yml` 起：Nacos、PostgreSQL、Redis
  - 服务之间调用的密钥自动生成，写在 `config/application-local.yml`
  - 先起 system，再同时起其余 13 个进程，最后经网关请求一次 system
  - 另有 `status`、`logs`、`restart`、`stop`、`deps`、`down`、`reset`
  - `restart` 在代码改过时先重新打包；端口被占、启动失败都报出原因
  - 管理员 `admin` 的初始口令默认 `123456`，首次登录要求修改，只在 `dev` 下有效
  - 每个服务默认带一组启动快、占内存少的 JVM 参数，只适合本机开发
  - 实测从零到 14 个进程全部起来约一分钟，合计占内存约 4.7 GB
  - 实测经网关登录、改口令，12 个业务服务各调通一个接口
  - 只起必需的四个：`./dev.sh up system auth desk gateway`，约 1.3 GB
  - `deploy/dev/nacos.sh` 只管 Nacos 这一个容器，新增子命令 `env`
- 后端多语言，随 mugsun-boot 同步过来：接口的提示语跟着请求的语言走
  - 公共层引入 mugsun-core 的 `mugsun-starter-i18n`，每个服务都带
  - 请求头 `Accept-Language` 是英文就回英文；没带或不认识的语言仍回中文
  - core 的英文句子放在公共层，地图、埋点、AI 的放在各自的服务里
  - 服务之间互相调用时把用户的语言带过去，对方报的业务失败也用这种语言
  - 整套自检会查：带英文请求头时，工作台服务和地图服务回的是英文
  - 网关自己拒绝请求时的提示语还只有中文
- AI 服务接入 Spring AI，随 mugsun-boot 同步过来
  - 注入 `ChatClient.Builder` 就能调「大模型配置」里的模型
  - 只引模型接口和对话客户端两个包（2.0.3），和单体版一样
  - 父 pom 的禁用规则改成只放行四个基础包；MCP、starter 仍然禁止
  - 接口文档的注解包仍跟着 springdoc 的版本：Spring AI 两个包里声明的旧版本都排除了
- 埋点新增「访问路径」分析，随 mugsun-boot 同步过来
  - 选一个页面当起点，看这些会话下一步去了哪些页面、有多少到这里就没有下一步
  - 接口 `GET /system/track/journey` 在埋点服务上，网关的路由不用改
  - 菜单和权限 `sys:track-journey:list` 在库的基线里，改完重建库
- 埋点的页面排行新增「入口页」和「退出页」，随 mugsun-boot 同步过来
  - `GET /system/track/pages` 多了 `type` 参数：`top`（默认）、`entry`、`exit`
  - 入口页带进入次数、跳出次数和跳出率，退出页带退出次数、浏览量和退出率
  - 接口在埋点服务上，网关的路由不用改；这次不改库
- 持续集成与镜像发布工作流（`.github/workflows/ci.yml`、`publish-images.yml`）
  - CI 自动执行工作流安全规则校验、同步锁校验、差异表校验与全量 `mvnw verify`
  - 标签触发或手动触发按 14 个构建目标发布多架构镜像到 GHCR
- 网关聚合接口文档（`MUGSUN_GATEWAY_API_DOCS`，默认关闭）
  - 开启后自动发现注册中心里的业务服务，提供 `/v3/api-docs/swagger-config` 与 `/v3/api-docs/{service}`
  - 提供相对路径的 `/swagger-ui/swagger-initializer.js` 并改写文档 `servers`，支持 `/api` 反代访问
- 内部调用显式降级与 `mugsun-cloud-system-api` 契约模块
  - `InnerClient` 新增 `callOrFallback`、`callOrDefault`、`callSlowOrFallback`
  - `system` 服务开放用户非敏感摘要与字典项内部接口，配套 `SystemApiClient` 供业务微服务复用
- 可观测性配套：网关支持从 W3C `traceparent` 提取追踪号；新增 `deploy/observability/` Prometheus + Grafana 模板
- 审批流 AI 预审节点在微服务版打通：审批流服务经 `/inner/ai/flow/approval` 转交 ai 服务执行，移除原禁用拦阻
- 内部调用查询时限扩展至 `JdbcTemplate`：`InnerJdbcTimeoutPostProcessor` 覆盖埋点库直连统计查询
- Kubernetes Helm Chart（`deploy/k8s/helm/mugsun-cloud`）、独立业务服务模板（`examples/mugsun-cloud-biz-template`）与单体微服务响应对拍脚本（`scripts/boot_cloud_parity.py`）
- 拆出零数据库依赖的内部通信内核模块 `mugsun-cloud-rpc`
  - 迁出 `/inner` 零信任协议与泳道灰度核心，通过 `InnerTenantScope` SPI 与业务层解耦
  - 新增声明式 `@InnerExchange`/`@InnerMethod`/`@InnerParam`、`InnerExchangeFactory` 自动降级与 `TypedInnerEndpoint`
  - `InnerProperties` 新增轮换窗口旧密钥（`previous-secret`）与路径级调用方白名单（`allowed-callers`）
  - `mugsun-cloud-system-api` 切换为仅依赖 `mugsun-cloud-rpc`，零 MyBatis/Flyway/Nacos/实体包袱

### 变更

- 说明里不再把业务服务说成四个。进程清单以仓库里的服务表和
  `smoke.sh` 的 `APP_SERVICES` 为准，分库说明指向文档站架构页
- mugsun-core 改用 Maven Central 上的发布版 `0.3.0`，构建前不用再先安装
  - 构建镜像时不再从 GitHub 取 mugsun-core 的源码来编译
  - `./dev.sh` 去掉自动安装 mugsun-core 的一步，子命令 `core` 一并去掉
  - 构建参数 `MUGSUN_CORE_REF`、环境变量 `MUGSUN_CORE_REPO` 不再使用
- 分布式锁改用 mugsun-core 的 `mugsun-starter-lock`，随 mugsun-boot 同步过来
  - 公共层引入这个组件，各服务都能用 `@DistributedLock` 和 `LockTemplate`
  - 换了 6 处：租户账号配额、流程发起、通知重试、日志清理、待删文件清理、埋点定时任务
  - 锁在 Redis 里的键名没有变，新旧版本的实例可以同时运行
  - 持有期间自动续期，不再靠固定的过期时间；进程崩溃后最多 30 秒放开
  - 这个组件在 mugsun-core `0.3.0` 里，镜像要重新构建

### 修复

- Prometheus 凭据文件属主修正：Prometheus 容器以 nobody(65534) 运行，凭据目录须归该用户，
  否则 credentials_file 读不到、全部目标抓取失败（分库冒烟实测）；gen-secrets 对存量文件一并纠偏
- Prometheus 抓取恢复（分库冒烟在第二台实测揪出）：监控令牌过滤器此前只认专用头，
  Prometheus 抓取配置只能发 Bearer，两边对不上、叠加编排里全部目标 DOWN。
  过滤器兼容 Authorization: Bearer 同一令牌（常量时间比较不变）；gen-secrets 新增
  prometheus 凭据文件（老卷从 service.env 自动平移同一令牌），observability 编排挂载后
  以 Bearer 凭据文件抓取。双实例真验证与全量冒烟在第二台复跑

- 无角色可达接口清单补登记节假日的 5 个只读工具接口（calendar/check/workdays/
  add-workdays/preset-years）：纯公开日历事实与工作日推算、不含租户/用户数据，
  管理页本身的查询/保存仍有权限码。整套冒烟扫尾在第二台/第三次单实例跑到此步才暴露清单漂移

- 与单体版同一道冻结守卫（规划第 9 项）：根 pom enforcer 新增禁止引入 core 的
  mugsun-starter-xss 与 mugsun-starter-holidays（boot 侧已有自己的实现，两边都不启用）

- 网关多实例限流编排显式化（规划第 8 项）：Helm 图表在网关副本数或 HPA 上限大于 1
  且限流存储不是 REDIS 时直接拒绝渲染，以前默认 2 副本 + MEMORY 是静默按副本放大上限；
  Compose 加注释说明单实例默认内存桶、多实例必须显式 REDIS+URI；Redis 探测失败的
  降级警告带上桶前缀（30 秒节流），双限流器共享同一桶的语义有自动化测试
- 内部调用验签与 XSS 次序钉住（规划第 7 项）：InnerXssOrderTest 断言验签过滤器
  排在 XSS 改写之前、XSS 默认关闭且跳过 /inner/**

- 系统未就绪不再用空规则放行（规划第 6 项）：接口权限/数据权限远程加载在启动期连不上
  system 时返回 null 而不是空集，加载器保持未加载态；守卫与数据引擎在未加载时拒绝
  （403 / 1 = 0），首次加载成功后恢复。探活与未登录请求不受影响（仍走鉴权层 401）

- 远程日志投递在途满载不再丢弃（规划第 5 项）：信号量占满时由调用线程同步投递同一条
  （业务多等一次往返、业务不失败）；对方明确回正忙（Kind.BUSY，肯定没执行）时补投一次，
  结果不确定的失败不重投防重复。同步兜底也失败才计数丢弃。

- 删租户清 AI 密钥不再静默跳过（规划第 4 项）：AI 在配置层面开启着却不可达、或清理
  调用失败时抛业务错误，删除事务回滚并提示没有清理干净；只有部署层面显式
  `MUGSUN_AI_ENABLED=false` 才跳过清理。运行时的 `ai.module.enabled=false` 不改变此口径

- 冒烟扰序重启段：依赖就绪后显式重启 AI 服务再查配置中心地址生效（此前靠抢时序碰运气：
  服务抢在 Nacos 前启动会回退包内地址且不再换，断言随机失败）

- 冒烟脚本的请求编号改成 32 位十六进制（与网关 TraceIdFilter 只沿用该形态的现行规则对齐；
  此前用的 `smoke-时间戳-进程号` 会被入口丢弃换新编号，按编号查网关/地图/埋点日志必然落空，
  与上一条密钥断言一样是第一轮改动后冒烟没跟上的旧口径）

- 编排密钥分卷修正：监控令牌不再写进网关的密钥文件，监控中心改用自己的一份
  `admin.env`（Nacos 账号 + 监控令牌）；`gen-secrets.sh` 对老卷自动平移旧令牌、
  网关文件只留 Nacos 账号（冒烟断言按此口径，新增 admin 文件的属主/权限检查）

- 审批流 AI 预审节点在微服务版真正打通（此前远程端口已就位，但启动类排除 ai 包扫描、
  监听器没装配，走到节点会被引擎静默跳过——预审失效且无提示）
  - 启动类加 `@Import(AiApprovalNodeListener.class)` 窄口径装配，执行经
    `RemoteAiFlowApprovalPort` 调 ai 服务内部接口；`AiApprovalListenerWiringTest` 钉住装配
  - 部署文档第 15 节与 CLAUDE 中「用不了 + Gate 拦截」的旧口径一并改正（Gate 类已随
    远程端口提交删除）

- 监控中心 CSRF 正式开启（此前关闭）：SBA 4.x 页面脚本经 sba-settings.js 注入令牌、
  axios 从 XSRF-TOKEN cookie 回填头；WebFlux 默认延迟令牌喂不上页面，本仓用同一令牌仓
  生成/复用并暴露 `_csrf`，请求处理器换普通型（裸令牌比对）；仅 POST /mcp 豁免
  （SBA UI 的 JSON-RPC fetch 不带头，且该端点只收 application/json，表单伪造造不出）
- 监控中心登录测试改走真实令牌流程（先取登录页令牌再 POST）
- 内部调用收口：支持逐调用方专属密钥（caller-secrets），配了专属密钥的调用方
  只认自己的密钥、共用密钥不再能冒充；allowed-callers 改严格语义（配了表则未列出
  路径一律拒绝），空表启动告警；待办内部接口要求调用方有专属密钥或在路径白名单内
- 无租户上下文的远程日志改落默认租户（不再按「全部租户」语义投递）
- 网关聚合 API 文档启用时启动告警（未登录可拉各服务 OpenAPI，提醒配受限路径）
- 新增 scripts/check_split_db_slices.py：分库切片与单体 PG 基线自动比对
  （表/列层面漂移即失败），8 个切片文件当前全对齐

- 物理分库首次启动会建出 8 个域库。此前 `psql -c` 不执行 `\gexec`，
  脚本失败后数据目录已初始化，容器再启动会跳过初始化，这些库一直不存在
- 可观测性编排叠在主编排上时，Prometheus 和 Grafana 挂
  `deploy/observability/` 里的配置。此前路径按 `deploy/docker/` 解析，文件对不上
- 分库冒烟的网关和 Prometheus 检查改为绕过 init 入口直接执行。
  密钥已生成时，init 入口对 `show` 以外的命令直接退出，检查没跑也会报通过
- 第三方库版本的比对漏了 `mugsun-cloud-ops` 下的 7 个服务，补进默认范围
  - 补上后查出任务服务的 guava 是 31.1，单体版是 33.3.1，已改成一致
  - 跟着 guava 走的 failureaccess、j2objc-annotations 也一致了
- 第三方库的版本和单体版打出的包对齐，此前有 5 个库不一致
  - tika-core 2.4.1 → 3.2.2，commons-io 2.16.1 → 2.20.0
  - commons-collections4 4.4 → 4.5.0，guava 33.4.8 → 33.3.1
  - mybatis-spring-boot-starter 3.0.5 → 3.0.3
  - 父 pom 不再引入 `spring-cloud-alibaba-dependencies`，只写 Nacos 组件的版本
- 网关不再把 `10.0.0.300` 这类像地址又不是地址的写法拿去查 DNS
  - 此前在什么名字都解析得出地址的网络里，它会被当成另一个不相干的地址
  - 影响可信代理、转发头里的地址和按客户端地址限制转发的名单
- 网关的可信代理有一条写错时拒绝启动，此前是记一条警告后忽略那一条
  - 忽略以后代理不被采信，所有请求的客户端地址都成了代理的地址
- 网关的开关变量留空时按默认值，和没有这个变量一样
  - 此前 `MUGSUN_GATEWAY_ACCESS_LOG`、`MUGSUN_GATEWAY_SLOW_MILLIS` 留空时启动不了
  - `MUGSUN_GATEWAY_DYNAMIC_ROUTES` 留空时也启动不了
  - 编排文件把没配的变量传成空值是常见写法；写错的值仍然拒绝启动
  - 网关的配置项改成只有一层：变量名就是配置项名换成大写加下划线
- 四个服务的日志每行带上请求编号，控制台和日志文件都带
  - 此前一行都没带：拿着网关给的编号，在服务的日志里查不到这次请求
  - 自检新增一项：同一个编号在网关、地图、埋点三处的日志里都要找得到
- AI 问图层、解读埋点数据：对方服务一个实例都没有时，提示「现在不在线」
  - 此前说的是「没有部署」，对方正在重启或者挂了的时候也是这句话
- 网关和各服务的日志写出去之前，把里面的凭证换成 `***`，控制台和文件都换
  - 此前 Nacos 停掉时，它的客户端会把访问令牌整个打进日志
  - 认四种写法：`accessToken=`、地址里的 `token=`、`password=`、JWT
  - 只有单元测试，自检还没有查这一项；详见 `docs/deployment.md` 第 11 节
- 构建镜像时带上 `mugsun-cloud-service-api` 目录
  - 此前放行清单里漏了它，镜像构建到拷这个目录那一步会报找不到
  - 新增测试：根 pom 的模块、Dockerfile 拷的目录、放行清单三处要一致
  - 还没有实际构建过镜像来证实
- 升级到 Spring Boot 4 以后 system 服务起不来：排除 LiteFlow 的监控接口
  - LiteFlow 2.16.3 新带的监控接口 `liteflow` 读不出参数名，启动时报错
  - 微服务版把监控接口全部打开才会碰到；单体版默认只开四个，不受影响
  - system 要最先启动，所以整套都用不了；升级时只跑了测试，没有真的启动
- 各服务的数据库连接池平时只留 2 个连接，上限仍是 10 个
  - 此前每个服务一启动就建满 10 个，12 个服务超过 PostgreSQL 默认的 100
  - 后启动的服务连不上库、启动失败；实测整套起来后的连接数从占满降到 36 个左右
  - 配置项是 `mybatis-flex.datasource.primary.minimum-idle`，埋点库的池同样
  - 生产的 `max_connections` 怎么算，见部署文档新加的第 21 节
- 监控接口直连必须带令牌，监控中心口令未改默认拒绝启动
  - MonitorAccessFilter 不再把「没带转发头」当监控中心：直连带对
    `MUGSUN_MONITOR_TOKEN`（头 X-Mugsun-Monitor-Token）才放行，health 本身只探活不回明细
  - 监控中心经 SBA InstanceWebClientCustomizer 带上同一令牌；编排 gen-secrets
    生成 64 位十六进制写进服务与监控中心各自的密钥文件（已有卷不回填，见部署文档）
  - 非 dev 环境监控口令未配或仍是 mugsun 时拒绝启动
- 机器号领不到拒绝启动，不再多实例共用 1 号
  - 运行中续期丢号且补领不到时关应用等重启；关闭开关仍共用 1（只给单实例）
