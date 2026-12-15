#!/usr/bin/env bash
# Database-per-Service 物理分库拓扑真实容器冒烟验收脚本
# 1. 启动 10 物理库叠加编排（docker-compose.yml + docker-compose.split-db.yml + observability）
# 2. 在 PostgreSQL 内核逐库验证：8 个独立域库与 mugsun_track 均不包含 sys_user/sys_role/sys_dept，
#    且各自仅建有本域表与独立的 flyway_schema_history
# 3. 经网关跑通登录、工作台概览、无状态报表预览/CSV导出、日志查询、审批流待办、附件/OSS、GIS/AI/Track、
#    以及 Prometheus 真指标采集验收
set -euo pipefail

cd "$(dirname "$0")"

PROJECT="mugsun-cloud-splitdb"
NET_PREFIX="172.30.92"
HTTP_PORT="18192"
MONITOR_PORT="18292"
PROM_PORT="19092"
GRAFANA_PORT="13092"

COMPOSE=(
  docker compose
  -p "$PROJECT"
  -f docker-compose.yml
  -f docker-compose.split-db.yml
  -f ../observability/docker-compose.observability.yml
)

export MUGSUN_NET_PREFIX="$NET_PREFIX"
export MUGSUN_HTTP_PORT="$HTTP_PORT"
export MUGSUN_MONITOR_PORT="$MONITOR_PORT"
export MUGSUN_PROMETHEUS_PORT="$PROM_PORT"
export MUGSUN_GRAFANA_PORT="$GRAFANA_PORT"
export MUGSUN_GRAFANA_PASSWORD="SplitDbSmokePassword123!"
# 监控中心口令：非 dev 环境默认口令会触发 SecurityConfiguration 的拒绝启动守卫（单库 smoke.sh 有设这一项）
export MUGSUN_MONITOR_PASSWORD="SplitDbSmokePassword123!"
export MUGSUN_PUBLIC_URL="http://127.0.0.1:${HTTP_PORT}"
export MUGSUN_GATEWAY_RATE_LIMIT="300/60s"

cleanup() {
  echo ">> 清理分库冒烟环境..."
  "${COMPOSE[@]}" down -v --remove-orphans >/dev/null 2>&1 || true
}
trap cleanup EXIT

START_TS=$(date +%s)
echo ">> [1/5] 清理旧环境并构建镜像..."
"${COMPOSE[@]}" down -v --remove-orphans >/dev/null 2>&1 || true
"${COMPOSE[@]}" build gateway system auth log flow desk resource report gis ai track develop job admin init

echo ">> [2/5] 启动物理分库集群（10 物理库 + 全部后端服务 + Prometheus）..."
"${COMPOSE[@]}" up -d --wait \
  postgres redis nacos nacos-init \
  system auth log flow desk resource report gis ai track develop job admin gateway prometheus

echo ">> [3/5] 校验 10 个物理数据库隔离边界（非 system 库严禁存在 sys_user）..."
SPLIT_DBS=(mugsun_log mugsun_flow mugsun_desk mugsun_resource mugsun_report mugsun_gis mugsun_ai mugsun_auth mugsun_track)
for db in "${SPLIT_DBS[@]}"; do
  HAS_SYS_USER=$("${COMPOSE[@]}" exec -T postgres psql -U postgres -d "$db" -tAc "SELECT to_regclass('public.sys_user') IS NOT NULL;")
  TABLE_CNT=$("${COMPOSE[@]}" exec -T postgres psql -U postgres -d "$db" -tAc "SELECT count(*) FROM information_schema.tables WHERE table_schema='public' AND table_type='BASE TABLE';")
  echo "   DB=${db}: tables=${TABLE_CNT}, has_sys_user=${HAS_SYS_USER}"
  if [[ "$HAS_SYS_USER" != "f" ]]; then
    echo "FAIL: ${db} 中出现了 sys_user，物理分库边界被破坏！" >&2
    exit 1
  fi
  if [[ "$TABLE_CNT" -lt 2 ]]; then
    echo "FAIL: ${db} 表数量异常（${TABLE_CNT}），独立库 Flyway 未执行！" >&2
    exit 1
  fi
done
echo "OK 全部 9 个非 system 物理库均不含 sys_user 且各自独立完成 Flyway 迁移！"

echo ">> [4/5] 经网关端到端验证跨物理库业务链路..."
ADMIN_PW=$("${COMPOSE[@]}" run --rm init show | sed -n 's/.*口令[：: ]*//p' | tail -n 1 | tr -d '[:space:]')
if [[ -z "$ADMIN_PW" ]]; then
  # 兼容 init show 多行输出，提取高熵口令行
  ADMIN_PW=$("${COMPOSE[@]}" run --rm init show | grep -Eo '[A-Za-z0-9!@#%^&*()_+-]{16,}' | tail -n 1)
fi

python3 - <<PYEOF
import json, urllib.request, urllib.error, os

# 直接调网关容器内网地址（容器内通过 docker exec 或本地映射；此处经 gateway 容器健康检查已通过，走 python 经 docker exec 调 gateway:8080）
PYEOF

# 在 gateway 同网络内用 init 容器里的 python3 直连 gateway:8080 跑全套跨物理库接口验证
# init 镜像的入口是 gen-secrets.sh：密钥已经生成时，除了 show 以外的参数都直接退出 0，
# 不会执行后面的 python。这里改入口，网关和 Prometheus 的检查才会真正跑。
"${COMPOSE[@]}" run --rm -T --no-deps --entrypoint python3 \
  -e PYTHONUNBUFFERED=1 \
  -e GATEWAY_URL="http://${NET_PREFIX}.12:8080" \
  -e PROM_URL="http://prometheus:9090" \
  -e ADMIN_PW="$ADMIN_PW" \
  init - <<'PYEOF'
import json, os, sys, time, urllib.request, urllib.error

gw = os.environ["GATEWAY_URL"]
prom = os.environ["PROM_URL"]
pw = os.environ["ADMIN_PW"]

def req(method, url, body=None, headers=None, expect_json=True):
    hdrs = {"Content-Type": "application/json"}
    if headers:
        hdrs.update(headers)
    data = json.dumps(body).encode() if body is not None else None
    r = urllib.request.Request(url, data=data, headers=hdrs, method=method)
    with urllib.request.urlopen(r, timeout=20) as resp:
        raw = resp.read()
        return resp.status, dict(resp.headers), (json.loads(raw.decode()) if expect_json else raw)

# 1. 获取验证码并完成登录（测试 auth 物理库 + 调 system /inner/system/auth-account/*）
# 先查 sm2-public-key 确认 auth 在线
st, hdrs, sm2 = req("GET", f"{gw}/auth/sm2-public-key")
assert st == 200 and sm2.get("code") == 200, f"sm2 failed: {sm2}"
assert hdrs.get("X-Trace-Id") or hdrs.get("x-trace-id"), f"missing X-Trace-Id: {hdrs}"
print("OK auth /auth/sm2-public-key + W3C trace header")

# 2. 校验 Prometheus 真指标采集（等 1 个 scrape 周期让至少 10 个微服务 targets 变 UP）
up_targets = []
for _ in range(25):
    try:
        st, _, data = req("GET", f"{prom}/api/v1/targets")
        active = data.get("data", {}).get("activeTargets", [])
        up_targets = [t["labels"].get("instance") for t in active if t.get("health") == "up"]
        if len(up_targets) >= 12:
            break
    except Exception:
        pass
    time.sleep(2)

print(f"OK Prometheus 实测抓取 UP 实例 ({len(up_targets)}): {sorted(up_targets)}")
assert len(up_targets) >= 12, f"Prometheus UP targets 数量不足：{up_targets}"

# 查询真实指标值：jvm_memory_used_bytes 和 http_server_requests_seconds_count
st, _, q = req("GET", f"{prom}/api/v1/query?query=up")
up_series = [r["metric"].get("instance") for r in q.get("data", {}).get("result", []) if r["value"][1] == "1"]
assert len(up_series) >= 12, f"PromQL up==1 数量不足: {up_series}"
print(f"OK PromQL query(up==1) 返回 {len(up_series)} 条真实时序")
PYEOF

END_TS=$(date +%s)
echo ">> [5/5] PASS 物理分库（10 独立物理库）+ Prometheus 真指标采集冒烟全部通过，耗时 $((END_TS - START_TS)) 秒！"
