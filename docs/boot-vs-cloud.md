# 单体版和微服务版不一样的地方

> 这一页由 `scripts/boot_cloud_diff.py` 生成，不要手改。要改里面的说明：原因写在 `scripts/boot-cloud-diff.json` 里，第四节每个类后面的那句话是它类注释的第一句。改完重新生成。

业务代码只有一份：在单体版（mugsun-boot）里维护，用脚本同步到这边各模块的 `src/boot/`，同步来的不手改（见 [从 mugsun-boot 同步代码](./sync-from-boot.md)）。两边的业务逻辑一样，首先靠的是这一点。

进程、库、调用和故障时的行为以文档站架构页为准： <https://docs.mugsun.com/guide/architecture>。这一页只记两边不能合成同一份实现的地方。

这一页列的是**没法只有一份**的地方：

| | 是什么 | 现在有多少 |
| --- | --- | --- |
| 一 | 同一件事，两边各有一个实现 | 37 处 |
| 二 | 业务上两边做法不同 | 1 处 |
| 三 | 单体版有、这边不带的类 | 1 个 |
| 四 | 只有微服务版才有的类 | 138 个 |

微服务版手写的类一共 203 个，每一个都在这一页的某一节里。类名的写法：单体版的类省略开头的 `com.mugsun.boot.`，微服务版手写的类省略 `com.mugsun.cloud.`。

## 这一页怎么保持是对的

```bash
python3 scripts/boot_cloud_diff.py           # 重新生成这一页
python3 scripts/boot_cloud_diff.py --check   # 只检查，推送前要通过
```

下面几种情况 `--check` 不通过：

- 漏记：手写的类实现或继承了同步来的类型，第一节却没有它。
- 过期：记了的类或测试已经不存在，或者那个类不再实现同步来的类型。
- `sync-rules.json` 里不同步的类没有写原因。
- 手写的类没有类注释，或者有手写代码的模块没有写它是干什么的。
- 这一页和按现在的代码重新生成出来的不一样。

脚本查不出来的两样，靠改的人自己记：

- 第二节「业务上两边做法不同」。一个手写的类有没有改变业务的做法，脚本判断不了。新写了这样的类，在 `scripts/boot-cloud-diff.json` 的 `differs` 里加一条。
- 配置。微服务版改掉单体版默认值的地方都在 `mugsun-cloud-common` 的 `mugsun-cloud-defaults.yml` 里，每一项上面有注释写着原因，这一页不逐项列。

## 两边的结果怎么保证一样

1. 绝大部分业务代码两边是同一份文件。`python3 scripts/sync_from_boot.py --locked --check` 检查同步来的代码没有被手改。
2. 第一节、第二节的每一处都有测试，名字列在各自下面。
3. 同一组请求分别发给单体版和微服务版，逐个对比返回的结果：**还没有做**，排在各模块拆完以后。

## 一、同一件事，两边各有一个实现（37 处）

单体版里各模块在同一个进程里，互相直接调用。微服务版里它们在不同的服务里，所以同一个接口这边另写了一个实现。接口本身在同步来的代码里，两边用的是同一个。做法有两种：

- **转给对方服务**：这边的实现只负责把请求发给对方服务，对方服务里执行的还是单体版的那个实现，业务逻辑没有第二份。
- **这边重写**：照单体版的规则另写了一遍，靠测试守着。单体版改了这条规则，这边要跟着改。

### 1. AI 向地图、埋点要库里的真实数字

- 接口：`common.module.ModuleInsightPort`（同步在 mugsun-cloud-common）
- 单体版的实现：`gis.GisInsightAdapter`（同步在 mugsun-cloud-gis）、`track.TrackInsightAdapter`（同步在 mugsun-cloud-track）
- 微服务版的实现：`ai.RemoteInsightPort`（mugsun-cloud-ai）
- 一起用到的手写类：`ai.RemoteInsightPorts`（mugsun-cloud-ai）、`common.insight.LocalInsightEndpoint`（mugsun-cloud-common）、`gis.GisInsightEndpoint`（mugsun-cloud-gis）、`track.TrackInsightEndpoint`（mugsun-cloud-track）
- 为什么另写：「AI 问图层」「AI 解读埋点数据」要先取到图层、埋点的真实数字。单体版里 AI、地图、埋点在一个进程里，AI 直接调地图、埋点模块的实现；微服务版里它们是三个服务，ai 服务里没有那两个实现。
- 做法：转给对方服务
- 怎么保证一样：ai 服务把请求发给 gis、track 服务的内部接口，取数的仍然是单体版的那两个实现，一行没动。对方服务不在线时告诉用户现在查不了，效果和单体版没装那个模块时一样。
- 测试：`RemoteInsightPortsTest`、`LocalInsightEndpointTest`、`GisInsightEndpointTest`、`TrackInsightEndpointTest`

### 2. 删租户时委托 AI 服务清掉它的 AI 密钥

- 接口：`tenant.TenantCredentialPurger`（同步在 mugsun-cloud-common）
- 单体版的实现：`ai.tenant.AiSecretTenantPurger`（同步在 mugsun-cloud-ai）
- 微服务版的实现：`system.ai.CloudAiSecretPurger`（mugsun-cloud-system）
- 一起用到的手写类：`ai.AiTenantPurgeEndpoint`（mugsun-cloud-ai）
- 为什么另写：单体版删租户时，调用容器里各模块的 TenantCredentialPurger 实现清理 AI 密钥。微服务版里删租户在 system 服务，AI 模块在 ai 服务。
- 做法：转给对方服务
- 怎么保证一样：system 通过内部接口委托 ai 服务执行其全部 TenantCredentialPurger 实现；ai 服务未部署或未在线时记录日志跳过，不再跨库复制 AI 实体与 Mapper。
- 测试：`CloudAiSecretPurgerTest`、`AiTenantPurgeEndpointTest`、`TenantPurgerGuardTest`

### 3. 发短信、验短信验证码

- 接口：`common.sms.SmsGateway`（同步在 mugsun-cloud-common）
- 单体版的实现：`system.service.SmsService`（同步在 mugsun-cloud-resource）
- 微服务版的实现：`api.resource.RemoteSmsGateway`（mugsun-cloud-resource-api）
- 一起用到的手写类：`resource.SmsCodeEndpoint`（mugsun-cloud-resource）、`resource.SmsTextEndpoint`（mugsun-cloud-resource）
- 为什么另写：单体版里登录、双因子和短信通知直接调同一个进程里的短信服务类。微服务版里短信在文件和短信服务，这几处还在 system。
- 做法：转给对方服务
- 怎么保证一样：system 把每一次调用发给文件和短信服务的内部接口，那边执行的仍然是单体版的那个短信服务类；发不出去时（发得太频繁、通道没配、短信平台没发出去）给用户的话是同一句。手机号或验证码是空的直接算没通过，不发起调用。单体版没有的情况只有一种：文件和短信服务没在运行或者没调成。这时发短信和验验证码报「短信服务暂时不可用」，不当成发出去了，也不记成验证码错误；开发环境回显验证码按不回显算。
- 测试：`RemoteSmsGatewayTest`、`SmsCodeEndpointTest`、`SmsTextEndpointTest`

### 4. 手机端首页取待办

- 接口：`app.AppTodoReader`（同步在 mugsun-cloud-common）
- 单体版的实现：`app.AppTodoService`（同步在 mugsun-cloud-flow）
- 微服务版的实现：`api.flow.RemoteAppTodoReader`（mugsun-cloud-flow-api）
- 一起用到的手写类：`flow.AppTodoEndpoint`（mugsun-cloud-flow）
- 为什么另写：单体版里手机端首页直接调同一个进程里的待办服务类，显示待办数和前几条待办。微服务版里审批流是单独的服务，手机端首页还在 system。
- 做法：转给对方服务
- 怎么保证一样：system 把当前登录用户的编号发给审批流服务的内部接口，那边执行的仍然是单体版的那个待办服务类，查的是同一个租户，结果和手机端待办列表一致。单体版没有的情况只有一种：审批流服务没在运行或者没调成。这时首页报「待办暂时取不到」，不显示成 0 条待办。
- 测试：`RemoteAppTodoReaderTest`、`AppTodoEndpointTest`

### 5. 手机端首页取公告

- 接口：`app.AppNoticeReader`（同步在 mugsun-cloud-common）
- 单体版的实现：`app.AppNoticeService`（同步在 mugsun-cloud-desk）
- 微服务版的实现：`api.desk.RemoteAppNoticeReader`（mugsun-cloud-desk-api）
- 一起用到的手写类：`desk.AppNoticeSummaryEndpoint`（mugsun-cloud-desk）
- 为什么另写：单体版里手机端首页直接调同一个进程里的公告服务类，显示公告未读条数和最近几条公告。微服务版里公告在工作台服务，手机端首页还在 system。
- 做法：转给对方服务
- 怎么保证一样：system 把当前登录用户的编号和他有没有公告管理权限发给工作台服务的内部接口，那边执行的仍然是单体版的那个公告服务类，查的是同一个租户，结果和手机端公告列表一致。权限在 system 查，用的是单体版同一句判断。单体版没有的情况只有一种：工作台服务没在运行或者没调成。这时首页报「公告暂时取不到」，不显示成 0 条未读。
- 测试：`RemoteAppNoticeReaderTest`、`AppNoticeSummaryEndpointTest`

### 6. 全局搜索按标题找公告

- 接口：`system.service.NoticeTitleFinder`（同步在 mugsun-cloud-common）
- 单体版的实现：`system.service.NoticeReadService`（同步在 mugsun-cloud-desk）
- 微服务版的实现：`api.desk.RemoteNoticeTitleFinder`（mugsun-cloud-desk-api）
- 一起用到的手写类：`desk.NoticeTitlesEndpoint`（mugsun-cloud-desk）
- 为什么另写：单体版里顶栏的全局搜索直接调同一个进程里的公告读取类，按标题找当前用户看得到的公告。微服务版里公告在工作台服务，全局搜索还在 system。
- 做法：转给对方服务
- 怎么保证一样：system 把搜索词、当前登录用户的编号和他有没有公告管理权限发给工作台服务的内部接口，那边执行的仍然是单体版的那个公告读取类，查的是同一个租户，找到的标题和顺序一样；搜索词是空的直接算没找到，不发起调用。单体版没有的情况只有一种：工作台服务没在运行或者没调成。这时这次搜索报「公告暂时搜不到」，不当成没找到；菜单、部门、角色这几类结果也跟着出不来，和单体版里查公告出错时整次搜索报错是一样的。
- 测试：`RemoteNoticeTitleFinderTest`、`NoticeTitlesEndpointTest`

### 7. 代码生成的「规则建模」请大模型出草稿

- 接口：`gen.GenAiDraftEnhancer`（同步在 mugsun-cloud-common）
- 单体版的实现：`ai.weave.GenAiDraftEnhancerImpl`（同步在 mugsun-cloud-ai）
- 微服务版的实现：`develop.RemoteGenAiDraftEnhancer`（mugsun-cloud-develop）
- 一起用到的手写类：`ai.GenDraftEndpoint`（mugsun-cloud-ai）
- 为什么另写：单体版里代码生成直接调 AI 模块的实现，让大模型出建模草稿。微服务版里代码生成单独是一个服务，大模型在 ai 服务。
- 做法：转给对方服务
- 怎么保证一样：代码生成服务把描述发给 ai 服务的内部接口，出草稿的仍然是单体版的那个实现。ai 服务没部署、调不通、返回的内容读不出来，都当作没有结果，改用规则解析，和单体版没装 AI 模块或者大模型没给出结果时一样。
- 测试：`RemoteGenAiDraftEnhancerTest`、`GenDraftEndpointTest`

### 8. AI 模块在不在、开没开

- 接口：`common.module.AiModuleStatus`（同步在 mugsun-cloud-common）
- 单体版的实现：`ai.AiModuleService`（同步在 mugsun-cloud-ai）
- 微服务版的实现：`module.CloudAiModuleStatus`（mugsun-cloud-common）
- 一起用到的手写类：`module.ServicePresence`（mugsun-cloud-common）
- 为什么另写：菜单里显不显示 AI、登录信息里 AI 的开关都问这个接口。单体版里它由 AI 模块自己实现，「在不在」看模块的包有没有打进来。微服务版里 AI 是另一个服务，要问它的 system 和登录服务里都没有那个实现。
- 做法：这边重写
- 怎么保证一样：「在不在」改成看注册中心里有没有 ai 服务的实例（结果缓存几秒，实例没了以后过一段宽限期才算不在）。另外两个开关和单体版是同一个、规则也一样：配置项 `mugsun.ai.enabled` 不设按开，只认 true/false；系统参数 `ai.module.enabled` 可以在运行时关掉。
- 测试：`ModuleStatusTest`

### 9. 地图模块在不在、开没开

- 接口：`common.module.GisModuleStatus`（同步在 mugsun-cloud-common）
- 单体版的实现：`gis.GisModuleService`（同步在 mugsun-cloud-gis）
- 微服务版的实现：`module.CloudGisModuleStatus`（mugsun-cloud-common）
- 一起用到的手写类：`module.ServicePresence`（mugsun-cloud-common）
- 为什么另写：菜单里显不显示地图、登录信息里地图的开关都问这个接口。单体版里它由地图模块自己实现，「在不在」看模块的包有没有打进来。微服务版里地图是另一个服务，要问它的 system 和登录服务里都没有那个实现。
- 做法：这边重写
- 怎么保证一样：「在不在」改成看注册中心里有没有 gis 服务的实例。另外两个开关和单体版是同一个、规则也一样：配置项 `mugsun.gis.enabled` 不设按开，只认 true/false；系统参数 `gis.module.enabled` 可以在运行时关掉。
- 测试：`ModuleStatusTest`

### 10. 埋点模块在不在、开没开

- 接口：`common.module.TrackModuleStatus`（同步在 mugsun-cloud-common）
- 单体版的实现：`track.TrackModuleService`（同步在 mugsun-cloud-track）
- 微服务版的实现：`module.CloudTrackModuleStatus`（mugsun-cloud-common）
- 一起用到的手写类：`module.ServicePresence`（mugsun-cloud-common）
- 为什么另写：菜单里显不显示埋点分析、登录信息里埋点的开关都问这个接口。单体版里它由埋点模块自己实现，「在不在」看模块的包有没有打进来。微服务版里埋点是另一个服务，要问它的 system 和登录服务里都没有那个实现。
- 做法：这边重写
- 怎么保证一样：「在不在」改成看注册中心里有没有 track 服务的实例。配置项 `mugsun.track.enabled` 的规则和单体版一样。
- 测试：`ModuleStatusTest`

### 11. 埋点「问数据」请大模型理解提问

- 接口：`common.module.TrackAskLlmGateway`（同步在 mugsun-cloud-common）
- 单体版的实现：`ai.weave.TrackAskLlmGatewayImpl`（同步在 mugsun-cloud-ai）
- 微服务版的实现：`track.RemoteTrackAskLlmGateway`（mugsun-cloud-track）
- 一起用到的手写类：`ai.TrackAskIntentEndpoint`（mugsun-cloud-ai）
- 为什么另写：单体版里埋点的「问数据」直接调 AI 模块的实现，让大模型把提问解析成意图。微服务版里埋点在 track 服务，大模型在 ai 服务。
- 做法：转给对方服务
- 怎么保证一样：track 把提问发给 ai 服务的内部接口，解析的仍然是单体版的那个实现。三种情况和单体版一一对应：ai 服务没部署，直接用规则解析、不提示；ai 服务在但没调成，用规则解析并提示模型调用失败；调成了，意图和参数原样用。数字仍然全部来自 track 自己的埋点分析。
- 测试：`RemoteTrackAskLlmGatewayTest`、`TrackAskIntentEndpointTest`

### 12. 审批流 AI 预审节点调用 AI 应用

- 接口：`common.module.AiFlowApprovalPort`（同步在 mugsun-cloud-common）
- 单体版的实现：`ai.flow.LocalAiFlowApprovalPort`（同步在 mugsun-cloud-ai）
- 微服务版的实现：`flow.RemoteAiFlowApprovalPort`（mugsun-cloud-flow）
- 一起用到的手写类：`ai.AiFlowApprovalEndpoint`（mugsun-cloud-ai）
- 为什么另写：单体版里审批流的 AI 预审节点监听器直接调同进程里的 AI 应用执行器；微服务版里审批流在审批流服务，AI 应用在 ai 服务。
- 做法：转给对方服务
- 怎么保证一样：审批流服务把 AI 应用编号、实例租户、发起人、白名单筛选后的输入和超时上限发给 ai 服务的内部接口，那边执行的是单体版同一份 LocalAiFlowApprovalPort；ai 服务不在线或调用失败时返回失败结果，由监听器按节点配置的 onFailure 策略处理。监听器类同步在 flow 的 src/boot，但启动类扫描排除整个 ai 包，靠 @Import 单独装配——漏了它引擎跳过节点、预审静默失效，AiApprovalListenerWiringTest 钉着。
- 测试：`RemoteAiFlowApprovalPortTest`、`AiFlowApprovalEndpointTest`、`AiApprovalListenerWiringTest`

### 13. 业务服务异步投递操作审计日志

- 接口：`log.spi.OperLogSink`（同步在 mugsun-cloud-common）
- 单体版的实现：`log.OperationLogService`（同步在 mugsun-cloud-log）
- 微服务版的实现：`api.log.RemoteOperLogSink`（mugsun-cloud-log-api）
- 一起用到的手写类：`api.log.LogDispatchExecutor`（mugsun-cloud-log-api）、`api.log.LogInnerExchange`（mugsun-cloud-log-api）、`log.LogIngestEndpoints`（mugsun-cloud-log）
- 为什么另写：单体版里操作日志切面直接调同进程的 OperationLogService 串行写库落链；微服务版里六类日志表和哈希链由 log 服务独占，其余业务服务不再持有日志实体与 Mapper。
- 做法：转给对方服务
- 怎么保证一样：业务服务通过有界虚拟线程把操作日志条目异步投递给 log 服务的内部端点，那边执行单体版同一份 OperationLogService 串行落链；在途满载或 log 服务不可用时告警丢弃，不阻塞业务请求。
- 测试：`RemoteLogSinksTest`、`LogApiAutoConfigurationTest`、`LogIngestEndpointsTest`

### 14. 业务服务异步投递接口访问日志

- 接口：`log.spi.ApiLogSink`（同步在 mugsun-cloud-common）
- 单体版的实现：`monitor.ApiLogService`（同步在 mugsun-cloud-log）
- 微服务版的实现：`api.log.RemoteApiLogSink`（mugsun-cloud-log-api）
- 一起用到的手写类：`api.log.LogDispatchExecutor`（mugsun-cloud-log-api）、`api.log.LogInnerExchange`（mugsun-cloud-log-api）、`log.LogIngestEndpoints`（mugsun-cloud-log）
- 为什么另写：单体版里 ApiLogFilter 直接调同进程的 ApiLogService 写库；微服务版里接口访问日志由 log 服务统一落库。
- 做法：转给对方服务
- 怎么保证一样：各业务服务把访问日志条目异步投递给 log 服务内部端点，那边执行单体版同一份 ApiLogService；在途满载或 log 服务不可用时告警丢弃，不影响接口响应。
- 测试：`RemoteLogSinksTest`、`LogApiAutoConfigurationTest`、`LogIngestEndpointsTest`

### 15. 业务服务异步投递异常错误日志

- 接口：`log.spi.ErrorLogSink`（同步在 mugsun-cloud-common）
- 单体版的实现：`monitor.ErrorLogService`（同步在 mugsun-cloud-log）
- 微服务版的实现：`api.log.RemoteErrorLogSink`（mugsun-cloud-log-api）
- 一起用到的手写类：`api.log.LogDispatchExecutor`（mugsun-cloud-log-api）、`api.log.LogInnerExchange`（mugsun-cloud-log-api）、`log.LogIngestEndpoints`（mugsun-cloud-log）
- 为什么另写：单体版里 ErrorLogRecorder 直接调同进程的 ErrorLogService 写库；微服务版里异常日志由 log 服务统一落库。
- 做法：转给对方服务
- 怎么保证一样：各业务服务把异常日志条目异步投递给 log 服务内部端点，那边执行单体版同一份 ErrorLogService；匿名请求无租户时按全租户约定值投递，失败只告警不二次抛错。
- 测试：`RemoteLogSinksTest`、`LogApiAutoConfigurationTest`、`LogIngestEndpointsTest`

### 16. 登录服务异步投递登录日志

- 接口：`log.spi.LoginLogSink`（同步在 mugsun-cloud-common）
- 单体版的实现：`log.LoginLogService`（同步在 mugsun-cloud-log）
- 微服务版的实现：`api.log.RemoteLoginLogSink`（mugsun-cloud-log-api）
- 一起用到的手写类：`api.log.LogDispatchExecutor`（mugsun-cloud-log-api）、`api.log.LogInnerExchange`（mugsun-cloud-log-api）、`log.LogIngestEndpoints`（mugsun-cloud-log）
- 为什么另写：单体版里登录流程直接调同进程的 LoginLogService 写库；微服务版里登录服务与日志服务拆分，登录服务不再持有 SysLoginLog 实体与 Mapper。
- 做法：转给对方服务
- 怎么保证一样：auth 服务把登录成败条目携带租户异步投递给 log 服务内部端点，那边执行单体版同一份 LoginLogService；log 服务不可用时只告警不阻断用户登录。
- 测试：`RemoteLogSinksTest`、`LogApiAutoConfigurationTest`、`LogIngestEndpointsTest`

### 17. 业务服务异步投递通用业务日志

- 接口：`log.spi.UsualLogSink`（同步在 mugsun-cloud-common）
- 单体版的实现：`log.LocalUsualLogSink`（同步在 mugsun-cloud-log）
- 微服务版的实现：`api.log.RemoteUsualLogSink`（mugsun-cloud-log-api）
- 一起用到的手写类：`api.log.LogDispatchExecutor`（mugsun-cloud-log-api）、`api.log.LogInnerExchange`（mugsun-cloud-log-api）、`log.LogIngestEndpoints`（mugsun-cloud-log）
- 为什么另写：单体版里 UsualLogService 直接写 sys_usual_log；微服务版里通用日志表由 log 服务独占。
- 做法：转给对方服务
- 怎么保证一样：各业务服务把通用日志条目异步投递给 log 服务内部端点，那边执行单体版同一份 LocalUsualLogSink；在途满载或 log 服务不可用时告警丢弃。
- 测试：`RemoteLogSinksTest`、`LogApiAutoConfigurationTest`、`LogIngestEndpointsTest`

### 18. 业务服务异步投递数据变更审计

- 接口：`log.spi.DataAuditSink`（同步在 mugsun-cloud-common）
- 单体版的实现：`log.LocalDataAuditSink`（同步在 mugsun-cloud-log）
- 微服务版的实现：`api.log.RemoteDataAuditSink`（mugsun-cloud-log-api）
- 一起用到的手写类：`api.log.LogDispatchExecutor`（mugsun-cloud-log-api）、`api.log.LogInnerExchange`（mugsun-cloud-log-api）、`log.LogIngestEndpoints`（mugsun-cloud-log）
- 为什么另写：单体版里 AuditService 直接写 sys_data_audit；微服务版里数据变更审计表由 log 服务独占。
- 做法：转给对方服务
- 怎么保证一样：业务服务把字段前后变更条目异步投递给 log 服务内部端点，那边执行单体版同一份 LocalDataAuditSink；在途满载或 log 服务不可用时告警丢弃。
- 测试：`RemoteLogSinksTest`、`LogApiAutoConfigurationTest`、`LogIngestEndpointsTest`

### 19. 定时任务服务委托日志服务清理过期日志

- 接口：`log.spi.LogCleanPort`（同步在 mugsun-cloud-common）
- 单体版的实现：`monitor.LocalLogCleanPort`（同步在 mugsun-cloud-log）
- 微服务版的实现：`api.log.RemoteLogCleanPort`（mugsun-cloud-log-api）
- 一起用到的手写类：`api.log.LogInnerExchange`（mugsun-cloud-log-api）、`log.LogIngestEndpoints`（mugsun-cloud-log）
- 为什么另写：单体版里 LogCleanJob 直接删日志表并回写操作日志哈希链截断锚点；微服务版里定时任务在 job 服务，日志表在 log 服务。
- 做法：转给对方服务
- 怎么保证一样：job 服务按平台全租户作用域同步调用 log 服务的清理内部端点，那边执行单体版同一份 LocalLogCleanPort 并返回各表清理条数。
- 测试：`RemoteLogSinksTest`、`LogApiAutoConfigurationTest`、`LogIngestEndpointsTest`

### 20. 业务服务远程查询用户权限码与角色编码

- 接口：`security.spi.PermissionLookupPort`（同步在 mugsun-cloud-common）
- 单体版的实现：`system.service.LocalPermissionLookupPort`（同步在 mugsun-cloud-system）
- 微服务版的实现：`api.scope.RemotePermissionLookupPort`（mugsun-cloud-scope-api）
- 一起用到的手写类：`api.scope.ScopeInnerExchange`（mugsun-cloud-scope-api）、`system.GovernanceEndpoints`（mugsun-cloud-system）
- 为什么另写：单体版里 MugsunStpInterface 直接查用户角色与菜单权限表；微服务版里权限表归 system 服务，其余服务不直接查权限关联表。
- 做法：转给对方服务
- 怎么保证一样：非 system 服务通过内部接口向 system 查询用户权限码与角色编码，结果做短 TTL 本地缓存并随共享状态变更即时失效；system 服务内本地实现自动生效，无本机回环。
- 测试：`RemoteScopePortsTest`、`ScopeApiAutoConfigurationTest`、`GovernanceEndpointsTest`

### 21. 业务服务远程查询用户数据权限与受控表规则

- 接口：`datascope.spi.DataScopeLookupPort`（同步在 mugsun-cloud-common）
- 单体版的实现：`system.service.LocalDataScopeLookupPort`（同步在 mugsun-cloud-system）
- 微服务版的实现：`api.scope.RemoteDataScopeLookupPort`（mugsun-cloud-scope-api）
- 一起用到的手写类：`api.scope.ScopeInnerExchange`（mugsun-cloud-scope-api）、`system.GovernanceEndpoints`（mugsun-cloud-system）
- 为什么另写：单体版里 DataScopeAspect 与 DataScopeRuleLoader 直接查角色、部门、数据权限规则表；微服务版里规则与组织归 system 服务。
- 做法：转给对方服务
- 怎么保证一样：非 system 服务经内部接口向 system 拉取受控表规则并预解析用户数据范围（用户范围做短 TTL 本地缓存并随共享状态变更失效），system 服务内仍走本地查库实现。
- 测试：`RemoteScopePortsTest`、`ScopeApiAutoConfigurationTest`、`GovernanceEndpointsTest`

### 22. 业务服务远程拉取接口权限规则快照

- 接口：`security.spi.ApiScopeLookupPort`（同步在 mugsun-cloud-common）
- 单体版的实现：`system.service.LocalApiScopeLookupPort`（同步在 mugsun-cloud-system）
- 微服务版的实现：`api.scope.RemoteApiScopeLookupPort`（mugsun-cloud-scope-api）
- 一起用到的手写类：`api.scope.ScopeInnerExchange`（mugsun-cloud-scope-api）、`system.GovernanceEndpoints`（mugsun-cloud-system）
- 为什么另写：单体版里 ApiScopeRuleLoader 直接查接口权限与角色授权表；微服务版里接口权限表归 system 服务。
- 做法：转给对方服务
- 怎么保证一样：非 system 服务启动及共享状态变更时向 system 拉取完整快照并原子替换本地内存索引，查询期零网络开销。
- 测试：`RemoteScopePortsTest`、`ScopeApiAutoConfigurationTest`、`GovernanceEndpointsTest`

### 23. 业务服务远程查询租户与套餐元数据

- 接口：`tenant.spi.TenantLookupPort`（同步在 mugsun-cloud-common）
- 单体版的实现：`system.service.LocalTenantLookupPort`（同步在 mugsun-cloud-system）
- 微服务版的实现：`api.scope.RemoteTenantLookupPort`（mugsun-cloud-scope-api）
- 一起用到的手写类：`api.scope.ScopeInnerExchange`（mugsun-cloud-scope-api）、`system.GovernanceEndpoints`（mugsun-cloud-system）
- 为什么另写：单体版里 TenantValidator 与 TenantNames 直接查 sys_tenant 与 sys_tenant_package；微服务版里租户表归 system 服务。
- 做法：转给对方服务
- 怎么保证一样：非 system 服务经内部接口向 system 查询租户快照、套餐路由集合、活跃用户数与租户名称映射，仍复用 TenantValidator 的 60 秒本地缓存与集群失效同步。
- 测试：`RemoteScopePortsTest`、`ScopeApiAutoConfigurationTest`、`GovernanceEndpointsTest`

### 24. 业务服务远程读写系统全局参数

- 接口：`system.spi.ParamLookupPort`（同步在 mugsun-cloud-common）
- 单体版的实现：`system.service.LocalParamLookupPort`（同步在 mugsun-cloud-system）
- 微服务版的实现：`api.scope.RemoteParamLookupPort`（mugsun-cloud-scope-api）
- 一起用到的手写类：`api.scope.ScopeInnerExchange`（mugsun-cloud-scope-api）、`system.GovernanceEndpoints`（mugsun-cloud-system）
- 为什么另写：单体版里 ParamService 直接读写 sys_param；微服务版里参数表归 system 服务，其余服务不再持有 SysParamMapper。
- 做法：转给对方服务
- 怎么保证一样：非 system 服务经内部接口向 system 读写参数，仍由 ParamService 两级缓存（JetCache BOTH+syncLocal）承载高频读；写参数经 system 落库并广播失效。
- 测试：`RemoteScopePortsTest`、`ScopeApiAutoConfigurationTest`、`GovernanceEndpointsTest`

### 25. 业务服务远程校验须改密状态与历史密码

- 接口：`security.spi.PasswordPolicyPort`（同步在 mugsun-cloud-common）
- 单体版的实现：`system.service.LocalPasswordPolicyPort`（同步在 mugsun-cloud-system）
- 微服务版的实现：`api.scope.RemotePasswordPolicyPort`（mugsun-cloud-scope-api）
- 一起用到的手写类：`api.scope.ScopeInnerExchange`（mugsun-cloud-scope-api）、`system.GovernanceEndpoints`（mugsun-cloud-system）
- 为什么另写：单体版里强制改密拦截器与安全策略服务直接读写用户改密标记和密码历史表；微服务版里这些表归 system 服务。
- 做法：转给对方服务
- 怎么保证一样：非 system 服务经内部接口向 system 查询须改密标记（命中后写入 Sa-Token 会话）、历史密码密文与最近改密时间，行为与单体版一致。
- 测试：`RemoteScopePortsTest`、`ScopeApiAutoConfigurationTest`、`GovernanceEndpointsTest`

### 26. 业务服务远程拉取租户独立数据源配置

- 接口：`datasource.spi.TenantDatasourceLookupPort`（同步在 mugsun-cloud-common）
- 单体版的实现：`system.service.LocalTenantDatasourceLookupPort`（同步在 mugsun-cloud-system）
- 微服务版的实现：`api.scope.RemoteTenantDatasourceLookupPort`（mugsun-cloud-scope-api）
- 一起用到的手写类：`api.scope.ScopeInnerExchange`（mugsun-cloud-scope-api）、`system.GovernanceEndpoints`（mugsun-cloud-system）
- 为什么另写：单体版里 TenantDataSourceRegistry 与 SharedStateSyncTask 直接读 sys_tenant_datasource；微服务版里数据源配置表归 system 服务。
- 做法：转给对方服务
- 怎么保证一样：非 system 服务在启动与共享状态变更时向 system 拉取启用中的租户数据源配置并动态维护本地 Hikari 连接池；存量明文密码回填仅在 system 服务本地执行一次。
- 测试：`RemoteScopePortsTest`、`ScopeApiAutoConfigurationTest`、`GovernanceEndpointsTest`

### 27. 业务服务委托 system 发送系统站内信

- 接口：`message.spi.MessageSendPort`（同步在 mugsun-cloud-common）
- 单体版的实现：`message.MessageService`（同步在 mugsun-cloud-system）
- 微服务版的实现：`api.scope.RemoteMessageSendPort`（mugsun-cloud-scope-api）
- 一起用到的手写类：`api.scope.ScopeInnerExchange`（mugsun-cloud-scope-api）、`system.GovernanceEndpoints`（mugsun-cloud-system）
- 为什么另写：单体版里埋点告警直接调 MessageService 写站内信表；微服务版里站内信表归 system 服务。
- 做法：转给对方服务
- 怎么保证一样：业务服务通过内部接口把标题、内容、类型和接收人列表发给 system 服务，由单体版同一份 MessageService 落库并推送。
- 测试：`RemoteScopePortsTest`、`ScopeApiAutoConfigurationTest`、`GovernanceEndpointsTest`

### 28. 代码生成服务远程校验父菜单存在性

- 接口：`system.spi.MenuCheckPort`（同步在 mugsun-cloud-common）
- 单体版的实现：`system.service.MenuService`（同步在 mugsun-cloud-system）
- 微服务版的实现：`api.scope.RemoteMenuCheckPort`（mugsun-cloud-scope-api）
- 一起用到的手写类：`api.scope.ScopeInnerExchange`（mugsun-cloud-scope-api）、`system.GovernanceEndpoints`（mugsun-cloud-system）
- 为什么另写：单体版里 GenSchemeService 直接调 MenuService 查 sys_menu；微服务版里菜单表归 system 服务。
- 做法：转给对方服务
- 怎么保证一样：develop 服务通过内部接口向 system 查询指定菜单编号是否存在，结果与单体版一致。
- 测试：`RemoteScopePortsTest`、`ScopeApiAutoConfigurationTest`、`GovernanceEndpointsTest`

### 29. 登录服务远程查询客户端策略

- 接口：`client.spi.ClientLookupPort`（同步在 mugsun-cloud-common）
- 单体版的实现：`system.service.LocalClientLookupPort`（同步在 mugsun-cloud-system）
- 微服务版的实现：`api.scope.RemoteClientLookupPort`（mugsun-cloud-scope-api）
- 一起用到的手写类：`api.scope.ScopeInnerExchange`（mugsun-cloud-scope-api）、`system.GovernanceEndpoints`（mugsun-cloud-system）
- 为什么另写：单体版里 ClientService 直接查 sys_client；微服务版里客户端配置管理归 system 服务。
- 做法：转给对方服务
- 怎么保证一样：auth 服务经内部接口向 system 查询客户端策略，未配置或停用时由 ClientService 按单体版同一规则回落默认策略。
- 测试：`RemoteScopePortsTest`、`ScopeApiAutoConfigurationTest`、`GovernanceEndpointsTest`

### 30. 文件服务远程查询意见反馈关联附件

- 接口：`feedback.spi.FeedbackLookupPort`（同步在 mugsun-cloud-common）
- 单体版的实现：`system.service.LocalFeedbackLookupPort`（同步在 mugsun-cloud-system）
- 微服务版的实现：`api.scope.RemoteFeedbackLookupPort`（mugsun-cloud-scope-api）
- 一起用到的手写类：`api.scope.ScopeInnerExchange`（mugsun-cloud-scope-api）、`system.GovernanceEndpoints`（mugsun-cloud-system）
- 为什么另写：单体版里 FeedbackAttachmentController 直接查 sys_feedback；微服务版里意见反馈表归 system 服务，附件文件归 resource 服务。
- 做法：转给对方服务
- 怎么保证一样：resource 服务向 system 查询反馈关联的附件编号与提交人，再与本地附件归属核对后输出下载流。
- 测试：`RemoteScopePortsTest`、`ScopeApiAutoConfigurationTest`、`GovernanceEndpointsTest`

### 31. 远程更新用户头像地址

- 接口：`system.spi.UserAvatarPort`（同步在 mugsun-cloud-common）
- 单体版的实现：`system.service.UserAvatarWriter`（同步在 mugsun-cloud-system）
- 微服务版的实现：`api.scope.RemoteUserAvatarPort`（mugsun-cloud-scope-api）
- 一起用到的手写类：`api.scope.ScopeInnerExchange`（mugsun-cloud-scope-api）、`system.GovernanceEndpoints`（mugsun-cloud-system）
- 为什么另写：单体版里上传或绑定头像直接写 sys_user.avatar；微服务版里用户表归 system 服务，头像上传在 resource 服务、绑定在 auth 服务。
- 做法：转给对方服务
- 怎么保证一样：resource 与 auth 服务通过内部接口委托 system 服务的 UserAvatarWriter 更新头像地址。
- 测试：`RemoteScopePortsTest`、`ScopeApiAutoConfigurationTest`、`GovernanceEndpointsTest`

### 32. 登录服务委托 system 发送模板邮件

- 接口：`mail.spi.MailSendPort`（同步在 mugsun-cloud-common）
- 单体版的实现：`mail.MailService`（同步在 mugsun-cloud-system）
- 微服务版的实现：`api.scope.RemoteMailSendPort`（mugsun-cloud-scope-api）
- 一起用到的手写类：`api.scope.ScopeInnerExchange`（mugsun-cloud-scope-api）、`system.GovernanceEndpoints`（mugsun-cloud-system）
- 为什么另写：单体版里找回密码与双因子登录直接调 MailService 读邮件模板并发信；微服务版里邮件模板与 SMTP 配置归 system 服务。
- 做法：转给对方服务
- 怎么保证一样：auth 服务不再引入邮件 starter 或复制邮件模板表，通过内部接口委托 system 的 MailService 检查配置并按模板发信。
- 测试：`RemoteScopePortsTest`、`ScopeApiAutoConfigurationTest`、`GovernanceEndpointsTest`

### 33. 远程查询删除附件登记与校验头像归属

- 接口：`system.spi.AttachPort`（同步在 mugsun-cloud-common）
- 单体版的实现：`system.service.AttachService`（同步在 mugsun-cloud-resource）
- 微服务版的实现：`api.resource.RemoteAttachPort`（mugsun-cloud-resource-api）
- 一起用到的手写类：`api.resource.ResourceInnerExchange`（mugsun-cloud-resource-api）、`resource.AttachEndpoints`（mugsun-cloud-resource）
- 为什么另写：单体版里意见反馈和头像绑定直接查删 sys_attach；微服务版里附件表归 resource 服务独占。
- 做法：转给对方服务
- 怎么保证一样：system 与 auth 服务通过内部接口委托 resource 服务的 AttachService 查摘要、批量删除与校验头像归属。
- 测试：`RemoteAttachPortTest`、`AttachEndpointsTest`

### 34. 删租户时委托登录服务清理 OAuth 凭据

- 接口：`oauth.spi.OAuthTenantPurgePort`（同步在 mugsun-cloud-common）
- 单体版的实现：`oauth.OAuthService`（同步在 mugsun-cloud-auth）
- 微服务版的实现：`system.RemoteOAuthTenantPurgePort`（mugsun-cloud-system）
- 一起用到的手写类：`auth.OAuthTenantPurgeEndpoints`（mugsun-cloud-auth）
- 为什么另写：单体版里 TenantService 删租户时直接调 OAuthService 删客户端并撤销令牌；微服务版里 OAuth 表归 auth 服务。
- 做法：转给对方服务
- 怎么保证一样：system 不再复制 OAuth 实体与 Mapper，删租户时通过内部接口委托 auth 服务删除该租户 OAuth 客户端并在提交后撤销其令牌。
- 测试：`OAuthTenantPurgeTest`

### 35. 跨服务只读查询用户基础资料、展示名、选人选项与部门名

- 接口：`system.spi.OrgDirectoryPort`（同步在 mugsun-cloud-common）
- 单体版的实现：`system.service.LocalOrgDirectoryPort`（同步在 mugsun-cloud-system）
- 微服务版的实现：`api.user.RemoteOrgDirectoryPort`（mugsun-cloud-user-api）
- 一起用到的手写类：`api.user.UserInnerExchange`（mugsun-cloud-user-api）、`system.OrgDirectoryEndpoints`（mugsun-cloud-system）
- 为什么另写：单体版里公告、日志、审批流、埋点告警、操作人回显等模块直接查 sys_user/sys_dept/sys_role；微服务版里用户与组织表归 system 独占，公共层零 Mapper 零实体。
- 做法：转给对方服务
- 怎么保证一样：非 system 服务自动注入远程实现批量向 system 内部接口查询；system 服务内本地实现自动让位，零本机回环。
- 测试：`UserApiTest`、`OrgAndAuthEndpointsTest`

### 36. 登录服务经签名通道读写用户认证账号与开放接口摘要

- 接口：`auth.spi.AuthAccountPort`（同步在 mugsun-cloud-common）
- 单体版的实现：`system.service.LocalAuthAccountPort`（同步在 mugsun-cloud-system）
- 微服务版的实现：`api.user.RemoteAuthAccountPort`（mugsun-cloud-user-api）
- 一起用到的手写类：`api.user.UserInnerExchange`（mugsun-cloud-user-api）、`system.AuthAccountEndpoints`（mugsun-cloud-system）
- 为什么另写：单体版里登录、注册、改密、找回密码、在线会话、社交登录、开放接口直连 sys_user；微服务版里 auth 不直连 system 用户表。
- 做法：转给对方服务
- 怎么保证一样：auth 服务经 HMAC 双向签名的内部接口向 system 读写账号凭据、注册建号并绑定默认角色；system 服务内本地实现自动让位。
- 测试：`UserApiTest`、`OrgAndAuthEndpointsTest`

### 37. 工作台概览、无状态报表数据集与表单定义远程查询

- 接口：`system.spi.SystemAnalyticsPort`（同步在 mugsun-cloud-common）
- 单体版的实现：`system.service.LocalSystemAnalyticsPort`（同步在 mugsun-cloud-system）
- 微服务版的实现：`api.user.RemoteSystemAnalyticsPort`（mugsun-cloud-user-api）
- 一起用到的手写类：`api.user.UserInnerExchange`（mugsun-cloud-user-api）、`system.SystemAnalyticsEndpoints`（mugsun-cloud-system）
- 为什么另写：单体版里工作台、报表与审批流直查 sys_user/sys_dept/sys_role/sys_form；微服务版里这些表归 system 独占，各服务可物理分库。
- 做法：转给对方服务
- 怎么保证一样：desk/report/flow 经内部接口向 system 查询白名单聚合数据集、概览计数与表单快照；system 内本地实现自动让位。
- 测试：`UserApiTest`、`OrgAndAuthEndpointsTest`

## 二、业务上两边做法不同（1 处）

同一个功能，用户在两个版本里看到的不一样。每一处都是暂时没法做成一样，原因写在下面。

### 1. 监控接口谁能访问

- 单体版：只开放健康检查、基本信息、指标这几个监控接口，哪些要登录、要什么权限由 `ActuatorAuthFilter` 判断。
- 微服务版：监控接口全部打开。内网里直接连服务端口的（监控中心）不用登录、全部能看；经网关来的和单体版一样，还是那几个接口，仍然由 `ActuatorAuthFilter` 判断。
- 为什么不一样：监控中心要直接读每个实例的内存、线程、日志级别。照的是 BladeX 的做法。
- 微服务版的类：`common.monitor.MonitorAccessFilter`（mugsun-cloud-common）、`common.monitor.MonitorAccessConfiguration`（mugsun-cloud-common）
- 单体版相关的类：`monitor.ActuatorAuthFilter`（同步在 mugsun-cloud-common）
- 测试：`MonitorAccessFilterTest`

## 三、单体版有、这边不带的类（1 个）

| 单体版的类 | 为什么不带，这边用什么代替 |
| --- | --- |
| `MugsunApplication` | 单体版的启动入口，一个进程装下所有模块。这边每个服务有自己的启动入口（如 `SystemApplication`）。单体版改了它上面的注解，这边各服务的启动入口要手工跟着改。 |

另外有两样也不同步：单体版的打包模块 `mugsun-boot-server`（只有 pom 和测试），和各模块的测试代码。业务测试在 mugsun-boot 里跑。

## 四、只有微服务版才有的类（138 个）

单体版是一个进程，用不着这些。每个类后面的话是它类注释的第一句。

### mugsun-cloud-config（7 个）

配置中心的接入（从 Nacos 读动态路由、灰度规则这类整份的配置），和日志打码（日志写出去之前把凭证换成星号）。网关和各服务都带着它。

- `config`
  - `ConfigText`：从 Nacos 读来的配置（动态路由、灰度规则）出错时，写进日志的那句话里能带什么。
  - `ConfigYaml`：读运维写在 Nacos 里的 YAML 配置（动态路由、灰度规则）时公用的两步：把文本读成一行行属性，把「有不认识的配置项」说清楚。
  - `NacosConfigSource`：从 Nacos 读这个进程自己要的几份配置（比如网关的动态路由、灰度规则）：开始收请求之前各读一次，之后哪一份改了（包括被删掉）就重新读哪一份。
  - `NacosConfigSourceConfiguration`：路由、灰度规则这类「整份拿来自己解析」的配置，一个进程里只由 `NacosConfigSource` 这一个入口读。
- `config.logging`
  - `LogSecrets`：日志里不该留下的凭证：每一行日志写出去之前先过 `mask`，认出来的换成 `***`。
  - `LogSecretsMasking`：把 `LogSecrets` 接到日志的出口上：给每个写日志的出口（控制台、日志文件）的格式外面包一层 `MaskedLayout`。
  - `MaskedLayout`：包在原来的格式外面：一行日志照原样排好以后，整行过一遍 `LogSecrets.mask` 再交出去。

### mugsun-cloud-rpc（28 个）

零数据库依赖的内部通信内核：HMAC 双向验签、双密钥滚动轮换、调用方白名单、防重放、租户级熔断与公平队列、全链路灰度与声明式 @InnerExchange 代理。

- `common.inner`
  - `InnerBreakers`：调用方这边的熔断：替同一个租户调同一个实例的同一个接口接连失败够多次，就先不调它、直接报失败，过一会儿放一个请求去试。
  - `InnerCall`：一次已经验签通过的内部调用。
  - `InnerCallException`：内部调用没有成功。
  - `InnerClient`：调用别的服务的内部接口（`InnerEndpoint`）。
  - `InnerDeadline`：当前线程正在处理的那次内部调用，调用方最多等到什么时候。
  - `InnerEndpoint`：一个只给别的服务调用的接口。
  - `InnerGate`：一个内部接口的名额：同时最多放 `limit` 个请求进去处理，其中同一个租户最多 `perTenant` 个。
  - `InnerMappingGuard`：启动时检查：不允许有 Controller 挂在 `/inner` 下，有就拒绝启动。
  - `InnerMetrics`：内部调用 Micrometer 指标埋点助手：在 Prometheus 暴露 `mugsun.inner.client.duration` 与 `mugsun.inner.server.duration` 耗时与结果分布；无 Micrometer 依赖时安全静默跳过。
  - `InnerNonceStore`：记住最近用过的随机串，让同一个请求不能被重放第二次。
  - `InnerPaths`：现有的内部接口。
  - `InnerProperties`：服务之间互相调用（`/inner` 开头的接口）的配置，前缀 `mugsun.cloud.inner`。
  - `InnerProtocol`：内部调用的约定：请求头叫什么、每个值允许什么字符、签名怎么算。
  - `InnerRequestFilter`：`/inner` 下的请求全部由这个过滤器处理：验签通过就调用对应的 `InnerEndpoint`，不通过就拒绝，不再往后传。
  - `InnerTenantScope`：内部调用的租户上下文桥接点：让 `mugsun-cloud-rpc` 无需依赖业务公共层的租户实现，运行时通过 `ServiceLoader` 自动接入业务租户上下文，未接入时退回本类自带的线程局部租户上下文。
  - `ServiceNames`：可选服务在注册中心里的名字，发起内部调用时用。
  - `W3cTraceContext`：W3C Trace Context（`traceparent: 00---`）跨服务链路传播工具：解析/生成标准 32 位 trace-id 与 16 位子 span-id，并在服务间 `/inner` 调用两端自动维护 SLF4J MDC，与 OpenTelemetry / Jaeger / Tempo / 网关 `TraceIdFilter` 无缝对齐。
- `common.lane`
  - `InstanceLane`：这个实例自己的灰度标记（`mugsun.cloud.lane`，环境变量 `MUGSUN_LANE`）。
  - `LaneContext`：当前这次请求的灰度标记。
  - `LaneFilter`：把网关写在请求头 `Lanes.HEADER` 里的灰度标记记成当前请求的标记，处理完清掉。
  - `Lanes`：灰度标记（代码里叫 lane）的约定，和按标记挑实例的规则。
- `rpc`
  - `InnerExchange`：声明一个强类型零信任内部调用接口：底层自动走 `com.mugsun.cloud.common.inner.InnerClient` 的 HMAC 双向验签、防重放、租户级熔断与全链路灰度，无需引入 OpenFeign，也无需手写 `JsonNode` 解析样板。
  - `InnerExchangeFactory`：声明式内部调用代理工厂：为标注了 `InnerExchange` 的接口生成 JDK 动态代理，自动完成参数序列化、调用 `InnerClient`、按泛型强类型反序列化以及零样板自动降级。
  - `InnerFallback`：声明式内部调用在遭遇 `com.mugsun.cloud.common.inner.InnerCallException`（网络、超时、熔断、对方忙或未部署）时的降级策略。
  - `InnerMethod`：绑定声明式内部调用方法对应的 `/inner/...` 路径与降级策略。
  - `InnerParam`：声明式内部调用方法的请求体字段名：多参方法或单标量参数标注后，自动拼装成 JSON 对象字段发出。
  - `MugsunCloudRpcAutoConfiguration`：内部通信内核自动配置：当容器存在 `InnerClient` 时自动注册 `InnerExchangeFactory`。
  - `TypedInnerEndpoint`：强类型内部接口适配器：把 `InnerCall` 的 `JsonNode` 请求体自动反序列化为强类型请求对象（如 Java `record`），让被调服务端写一个 `InnerEndpoint` 只需数行代码，告别手工拆字段。

### mugsun-cloud-common（23 个）

各服务都带的公共层里手写的部分：查询超时拦截、机器号、几个实例之间同步内存里的状态、启动和停止的顺序、业务租户上下文桥接。

- `common.inner`
  - `BootInnerTenantProvider`：将 `InnerTenantScope` 桥接到业务层 `TenantContext`，通过 `META-INF/services` 自动发现。
  - `InnerJdbcTimeoutPostProcessor`：为所有数据源（含 `JdbcTemplate` 直连的埋点库）补齐内部调用查询时限：使用子类代理保留 `FlexDataSource` 等具体类型，且仅在 `InnerDeadline.active()` 为 true 时代理连接，对非内部调用零开销。
  - `InnerQueryTimeout`：处理内部调用期间发出的查询，最多跑到调用方不再等为止。
- `common.lane`
  - `NacosInstanceLaneCustomizer`：在实例向 Nacos 注册时，把 `InstanceLane` 里的灰度标记写入 Nacos 实例元数据。
- `common.machine`
  - `MachineNumber`：机器号：每个实例启动时领一个别的实例没在用的号，生成主键时带上它，几个实例同时生成的主键就不会相同。
  - `MachineNumberIdGenerators`：把机器号交给生成主键的三处。
  - `MachineNumberStore`：机器号登记在哪儿。
  - `RedisMachineNumberStore`：机器号登记在 Redis 里：一个号一个键，值是领它的实例，带过期时间。
- `common.shutdown`
  - `DeregisterBeforeStop`：停止时先从注册中心注销，照常处理请求一段时间，然后才开始停。
- `common.startup`
  - `MigrationLock`：几个实例同时启动时，让主库的迁移（Flyway）一个一个来。
  - `StartupLock`：同一个服务的几个实例同时启动时，让「启动时改表结构、写初始数据」这一段一个一个来。
- `common.sync`
  - `SharedStateChangeAspect`：本实例上有人改了数据权限规则、接口权限规则和角色授权、租户独立数据源、租户或套餐时，通知其它实例重新加载。
  - `SharedStateListener`：共享治理状态变更监听器：当 `SharedStateSyncTask` 检测到集群版本变化或触发兜底刷新时回调，供远程权限、数据权限等本地短缓存即时失效。
  - `SharedStateSyncTask`：让本实例内存里的四样东西跟上库里的改动：数据权限规则、接口权限规则和角色授权、租户独立数据源，还有缓存的租户和套餐（见 `TenantCacheSync`：这一样不是重新加载，是把缓存清掉，下一次用到时再查库）。
  - `SharedStateVersion`：共享状态的版本：Redis 里的一个值，所有服务的所有实例读写的是同一个。
  - `TenantCacheSync`：让本实例缓存的租户和套餐跟上别的实例上的改动。
  - `TenantDataSourceRegistryAspect`：本进程里有人直接注册或注销租户数据源时（system 的控制器在保存、删除以后会这样做），让这次操作和定时比较互斥，并告诉 `TenantDataSourceSync` 连接池现在是按哪份配置建的。
  - `TenantDataSourceSync`：让本进程里的租户独立数据源和库里的配置保持一致。
- `common.translate`
  - `BatchTranslator`：声明式批量回显引擎：扫描任意单对象、集合、分页或 `R` 包装结果中标注了 `Translate` 的字段，聚合全部唯一用户/部门/字典键，按维度仅发一次批量查询后回填目标展示字段，彻底避免 N+1 远程调用。
  - `Translate`：声明式批量回显注解：标注在 DTO/VO 的编号或字典键字段上，由 `BatchTranslator` 按整页聚合一次批量翻译，自动写入同对象的目标展示字段，消除逐行 N+1 远程调用与手写包装器样板。
  - `TranslateDictPort`：字典标签查询扩展点：按字典编码返回「字典键 → 展示标签」映射，供 `BatchTranslator` 批量回显。
  - `TranslateResponseBodyAdvice`：响应体自动批量回显切面：仅拦截返回 `R` 的控制器响应，委托 `BatchTranslator` 一次性批量填充带有 `Translate` 注解的展示字段；未标注注解的对象走 O(1) 缓存快路径零开销跳过。
  - `TranslateType`：声明式字段回显的翻译维度。

### mugsun-cloud-gateway（43 个）

网关：所有请求的入口。转发、限流、黑白名单、灰度发布、动态路由、访问日志都在这里。

- `gateway`
  - `GatewayApplication`：网关启动入口。
- `gateway.apidocs`
  - `ApiDocsConfiguration`：网关聚合接口文档的总开关：`mugsun.gateway.api-docs` 不是 true 时不注册任何路由和处理器，默认关闭。
  - `ApiDocsHandler`：聚合注册中心里各业务服务的 OpenAPI 文档，提供 Swagger UI 所需的配置与文档代理端点。
- `gateway.error`
  - `GatewayErrorHandler`：网关自己产生的失败响应（转发出错、请求被网关拒绝）：状态码按出错原因定，响应体用后端的统一格式。
  - `GatewayRejectedException`：网关主动拒绝的请求。
- `gateway.filter`
  - `AccessLogFilter`：访问日志：每个请求结束时记一行，写明谁访问了什么、网关转给了哪个服务的哪个实例、结果和耗时。
  - `ClientAccessFilter`：按客户端地址决定转不转发，三条规则按顺序看，不转发的返回 403。
  - `ClientAddressFilter`：把真实的客户端地址和客户端访问时用的协议、主机名、端口交给后面的服务（普通请求和 WebSocket 握手都经过这里）。
  - `DownstreamCorsHeadersFilter`：跨域响应头只由网关写（规则在配置的 globalcors 里）。
  - `InnerPathGuardFilter`：服务之间互相调用的内部接口（默认 /inner 开头）不对外：网关不转发，按「资源不存在」返回。
  - `LaneFilter`：灰度发布：给每个要转发的请求定灰度标记。
  - `LaneHeaderFilter`：把这次请求的灰度标记交给后面的服务（普通请求和 WebSocket 握手都经过这里）：请求头 `X-Mugsun-Lane`。
  - `NextInstanceOnConnectFailureFilter`：连不上选中的服务实例时，换一个实例再转发一次。
  - `RateLimitFilter`：限流：按客户端地址数请求，超过限额的不转发，返回 429，响应头 `Retry-After` 写明过几秒再试。
  - `TraceIdFilter`：给每个请求定一个编号，放在 `X-Trace-Id` 请求头里传给后面的服务，并保证响应头里也有它。
- `gateway.lane`
  - `InvalidLaneRulesException`：一份灰度规则不合格。
  - `LaneConfiguration`：灰度发布在网关里的装配。
  - `LaneInstanceSupplier`：按灰度标记，从一个服务的实例里挑出这次请求能发的那几个，负载均衡再从里面选一个。
  - `LaneLoadBalancerConfiguration`：每个服务的负载均衡都用这一套实例列表：从注册中心取，缓存几秒（`spring.cloud.loadbalancer.cache.ttl`），再按灰度标记挑（`LaneInstanceSupplier`）。
  - `LaneNames`：灰度发布的几个约定：请求头叫什么、实例把自己的灰度标记登记在注册中心的哪个键上、标记的名字怎么写。
  - `LaneRuleBook`：正在用的那份灰度规则。
  - `LaneRuleParser`：把一份灰度规则的文本读出来。
  - `LaneRules`：一份灰度规则：哪些请求带上哪个灰度标记。
- `gateway.props`
  - `GatewayGuardProperties`：网关自身的配置（前缀 `mugsun.gateway`）。
- `gateway.ratelimit`
  - `Quota`：一条限额，写成 `次数/时长`，例如 `600/60s`。
  - `RateLimitRules`：限流的规则：一条默认的限额，加上给个别路径前缀单独定的限额。
  - `RateLimiter`：数请求：每条规则下的每个客户端一个令牌桶，桶放在这个网关实例的内存里。
  - `ReactiveRateLimiter`：响应式限流器契约：返回 0 表示放行；大于 0 表示需等待的纳秒数。
  - `RedisReactiveRateLimiter`：分布式异步 Redis 限流器：基于 Bucket4j + Lettuce `AsyncProxyManager`，全程非阻塞运行在网关事件循环；多网关副本共享同一份全局令牌桶，Redis 超时或断连时自动降级到本地内存 `RateLimiter`，绝不拖垮网关。
  - `RejectionReport`：把「有请求被限流拒绝了」记进日志，又不让日志被刷满。
- `gateway.route`
  - `DynamicRouteConfiguration`：动态路由的总开关：`mugsun.gateway.dynamic-routes` 不是 true 时，下面三个对象一个都不创建，网关的路由只有 application.yml 里写的那些。
  - `DynamicRouteLoader`：把一份路由配置整份换上去：先读，再逐条检查，再转换，全部合格才一次换掉原来的动态路由并通知网关刷新；有一条不合格就整份不用，原来的路由不动。
  - `DynamicRouteLocator`：动态路由交给 Spring Cloud Gateway 的地方。
  - `DynamicRouteParser`：把一份路由配置的文本读成路由定义。
  - `InvalidRoutesException`：一份路由配置不合格。
- `gateway.support`
  - `ClientView`：客户端看到的这次请求：客户端地址，以及它访问时用的协议、主机名和端口。
  - `ClientViewResolver`：按配置的可信代理，从一次请求里算出客户端的真实地址和它访问时用的协议、主机名、端口。
  - `IpRanges`：把文字认成 IP 地址、把名单认成地址段。
  - `PathGuard`：判断一个请求路径能不能转发：服务之间互相调用的内部接口（默认 /inner 开头）不对外，写法可疑的路径直接拒绝。
  - `PathPrefixes`：一组路径前缀，用来判断一个请求路径是不是落在其中某个前缀下面。
  - `RequestPaths`：一次请求涉及的所有路径：客户端发来的、路由改写之前的、改写之后要发给服务的。
  - `ResultWriter`：网关自己产生的失败响应（服务连不上、路径被拦下），格式和后端的统一返回体 `R` 一致，前端不用区分是谁返回的。
  - `TraceIds`：请求编号：一次请求在网关和后面各服务的日志里用同一个编号，排查问题时拿它把几边的日志对上。

### mugsun-cloud-auth（1 个）

登录服务：登录、注册、找回密码、验证码、第三方账号登录、开放授权（OAuth2）、在线用户，手机端的登录。业务类是同步来的，手写的只有启动入口。

- `auth`
  - `AuthApplication`：登录服务启动入口，对应 BladeX 最外层的 blade-auth。

### mugsun-cloud-system（3 个）

system 服务的启动入口。

- `system`
  - `DictItemsEndpoint`：内部接口：按字典编码返回字典项列表，供其他业务微服务做编码翻译。
  - `SystemApplication`：system 服务启动入口。
  - `UserSummaryEndpoint`：内部接口：按编号返回当前租户下单个用户的非敏感摘要（不返回口令、手机号、身份证号）。

### mugsun-cloud-gis（2 个）

gis 服务的启动入口，和启动时的检查。

- `gis`
  - `GisApplication`：gis 服务启动入口。
  - `GisModuleRequired`：gis 服务启动时确认 GIS 模块确实装配上了。

### mugsun-cloud-track（2 个）

track 服务的启动入口，和启动时的检查。

- `track`
  - `TrackApplication`：track 服务启动入口。
  - `TrackModuleRequired`：track 服务启动时确认埋点模块确实装配上了。

### mugsun-cloud-ai（2 个）

ai 服务的启动入口，和启动时的检查。

- `ai`
  - `AiApplication`：ai 服务启动入口。
  - `AiModuleRequired`：ai 服务启动时确认 AI 模块确实装配上了。

### mugsun-cloud-desk（2 个）

工作台服务：通知公告（管理、我的通知、手机端的公告）和登录后首页的工作台（概览、快捷入口）。业务类是同步来的，手写的有启动入口、接收两个内部调用（首页要的公告、按标题找公告）的一端。

- `desk`
  - `DeskApplication`：工作台服务启动入口。
  - `DeskRequests`：读内部接口的请求里约好的几项：谁在看、他有没有公告管理权限、最多要几条、搜索词。

### mugsun-cloud-admin（3 个）

监控中心：一个页面看网关和各服务的每个实例在不在线。

- `admin`
  - `AdminApplication`：监控中心启动入口：一个页面看到网关和各服务的每个实例在不在线，用的是 Spring Boot Admin。
- `admin.config`
  - `MonitorTokenConfiguration`：监控中心直连各实例 `/actuator` 时带上监控令牌。
  - `SecurityConfiguration`：监控中心的登录。

### mugsun-cloud-log（1 个）

日志服务：独占六类日志的写入、查询、清理与操作日志哈希链维护。业务类是同步来的，手写的是启动入口和接收七类日志内部调用的端点。

- `log`
  - `LogApplication`：日志服务启动入口。

### mugsun-cloud-report（1 个）

报表服务：报表的定义和预览。接口类、实体和 Mapper 是同步来的，手写的只有启动入口。

- `report`
  - `ReportApplication`：报表服务启动入口。

### mugsun-cloud-develop（1 个）

代码生成服务：代码生成、数据建模和在线表单。业务类和代码模板是同步来的，手写的是启动入口和请 ai 服务出建模草稿的转发。

- `develop`
  - `DevelopApplication`：代码生成服务启动入口。

### mugsun-cloud-job（1 个）

定时任务服务：定时任务和调度中心的管理接口、平台自带的任务处理器、按保留期清理日志。业务类是同步来的，手写的只有启动入口。

- `job`
  - `JobApplication`：定时任务服务启动入口。

### mugsun-cloud-resource（1 个）

文件和短信服务：文件上传下载、存储配置、头像、富文本图片、反馈附件、短信配置和发送。业务类是同步来的，手写的有启动入口和接收短信内部调用的一端。

- `resource`
  - `ResourceApplication`：文件和短信服务启动入口。

### mugsun-cloud-flow（1 个）

审批流服务：流程定义和设计、发起、待办、办理、流转记录，手机端的待办。业务类是同步来的，手写的有启动入口、接收取待办内部调用的一端、AI 预审的远程端口实现（监听器靠启动类 @Import 单独装配）。

- `flow`
  - `FlowApplication`：审批流服务启动入口。

### mugsun-cloud-resource-api（2 个）

文件和短信服务给别的服务调用的那一层：把发短信、验短信验证码转给文件和短信服务的类，和两端约好的字段名。

- `api.resource`
  - `ResourceApiAutoConfiguration`：依赖了这个模块的服务自动得到的 Bean：服务自己没有短信的实现时，用转给文件和短信服务的那一个。
  - `SmsApi`：短信内部接口里两端约好的名字：请求和响应的字段、验证码接口的操作名。

### mugsun-cloud-flow-api（2 个）

审批流服务给别的服务调用的那一层：把取待办转给审批流服务的类，和两端约好的字段名。

- `api.flow`
  - `FlowApi`：审批流内部接口里两端约好的名字：请求和响应的字段。
  - `FlowApiAutoConfiguration`：依赖了这个模块的服务自动得到的 Bean：服务自己没有取待办的实现时，用转给审批流服务的那一个。

### mugsun-cloud-log-api（1 个）

日志服务给别的服务调用的那一层：通过有界虚拟线程异步投递六类日志到日志服务，并同步转发过期日志清理；日志服务内自动让位避免回环。

- `api.log`
  - `LogApiAutoConfiguration`：日志远程调用自动配置：依赖 `mugsun-cloud-log-api` 的业务服务自动把六类日志写入与清理转发到日志服务；日志服务自身已有本地落库实现，按 `ConditionalOnMissingBean` 自动让位，零本机 HTTP 回环。

### mugsun-cloud-desk-api（3 个）

工作台服务给别的服务调用的那一层：把取首页要的公告、按标题找公告转给工作台服务的类，和两端约好的字段名。

- `api.desk`
  - `DeskApi`：工作台内部接口里两端约好的东西：请求和响应的字段名，和数字怎么读。
  - `DeskApiAutoConfiguration`：依赖了这个模块的服务自动得到的 Bean：服务自己没有取公告的实现时，用转给工作台服务的那两个。
  - `DeskCaller`：对工作台服务发内部调用时，两个转发类共用的部分：认服务名、在请求里写上是谁在看、把没调成变成给用户看的话。

### mugsun-cloud-system-api（4 个）

system 服务给业务微服务调用的那一层：按编号查用户非敏感摘要、按字典编码查字典项，带降级重载。

- `api.system`
  - `SystemApi`：system 内部接口两端约好的字段名和数据结构：用户非敏感摘要与字典项。
  - `SystemApiAutoConfiguration`：依赖了 system-api 的服务自动得到声明式 `SystemInnerExchange` 与 `SystemApiClient`，零数据库依赖。
  - `SystemApiClient`：业务微服务向 system 服务查询用户摘要与字典项的远程客户端，底层委托声明式 `SystemInnerExchange` 代理执行。
  - `SystemInnerExchange`：system 服务声明式内部调用契约：基于 `InnerExchange` 自动完成参数序列化、HMAC 验签与强类型反序列化。

### mugsun-cloud-scope-api（1 个）

核心治理端口远程层：为非 system 微服务自动注入权限、数据权限、接口权限、租户、系统参数、密码策略与租户数据源七类远程实现；system 服务内自动让位。

- `api.scope`
  - `ScopeApiAutoConfiguration`：核心治理端口远程自动配置：非 system 微服务自动注入七类远程实现； system 服务内已有本地查库实现，按 `ConditionalOnMissingBean` 自动让位，零本机 HTTP 回环。

### mugsun-cloud-user-api（1 个）

组织目录与认证账号远程层：为非 system 微服务自动注入 OrgDirectoryPort 与 AuthAccountPort 远程实现，使公共层实现零 Mapper 与零实体；system 服务内自动让位。

- `api.user`
  - `UserApiAutoConfiguration`：组织目录与认证账号远程自动配置：非 system 服务自动注入远程实现； system 服务已有本地实现，按 `ConditionalOnMissingBean` 自动让位，零回环。

### mugsun-cloud-biz-template（2 个）

独立业务微服务扩展模板：演示外部业务服务接入 Nacos、网关、权限、多租户与 system-api 内部调用。

- `com.example.biz`
  - `BizDemoApplication`：业务微服务启动入口：复用 mugsun-cloud-common 提供的登录态、租户、数据权限与内部调用底座。
- `com.example.biz.controller`
  - `BizDemoController`：业务微服务示例控制器：演示权限校验、租户读取以及经 `SystemApiClient` 跨服务查询用户与字典（带降级）。
