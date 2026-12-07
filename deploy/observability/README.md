# 可观测性（指标与链路追踪）

本目录提供开箱即用的 Prometheus + Grafana 监控叠加编排，以及 OpenTelemetry 链路追踪接入方式。

## 1. 启动 Prometheus + Grafana

在仓库根目录执行（与主编排叠加，共享同一容器网络）：

```bash
MUGSUN_GRAFANA_PASSWORD='<自行设置口令>' \
  docker compose \
  -f deploy/docker/docker-compose.yml \
  -f deploy/observability/docker-compose.observability.yml \
  up -d
```

- Prometheus：`http://127.0.0.1:9090`（抓取 12 个业务服务的 `/actuator/prometheus`）
- Grafana：`http://127.0.0.1:3000`（已预置 `Mugsun Cloud Overview` 仪表盘：在线实例数、QPS、5xx 率、P95 延迟、JVM 堆与 HikariCP 活跃连接）

## 2. 接入 OpenTelemetry 链路追踪

网关已兼容 W3C `traceparent` 请求头：上游传入合法 `traceparent` 且未显式传 `X-Trace-Id` 时，网关自动提取其中的 32 位 `trace-id` 写入 `X-Trace-Id`，使日志编号与链路追踪平台完全一致。

生产接入 OpenTelemetry Collector / Jaeger / Tempo 时，无需改代码，在 `MUGSUN_JAVA_OPTS` 挂载官方 `opentelemetry-javaagent.jar` 即可：

```bash
MUGSUN_JAVA_OPTS="-Xmx512m -javaagent:/opt/otel/opentelemetry-javaagent.jar \
  -Dotel.exporter.otlp.endpoint=http://otel-collector:4317 \
  -Dotel.traces.sampler=parentbased_traceidratio \
  -Dotel.traces.sampler.arg=0.1"
```
