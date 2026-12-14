#!/bin/bash
# Mugsun 物理分库初始化脚本（Database-per-Service 拓扑，紧跟 00-init-db.sh 执行）
# 为 log / flow / desk / resource / report / gis / ai / auth 八个业务域创建独立物理数据库，
# 与主库 mugsun、埋点库 mugsun_track 合计 10 个独立物理库，并按需预装 postgis 与 pgvector 扩展。
set -euo pipefail

SPLIT_DBS=(
  mugsun_log
  mugsun_flow
  mugsun_desk
  mugsun_resource
  mugsun_report
  mugsun_gis
  mugsun_ai
  mugsun_auth
)

# psql -c 不会执行 \gexec：反斜杠被当成 SQL 发给服务器，建库失败，脚本退出。
# 数据目录这时已经初始化完，容器再启动会跳过 initdb.d，这几个库就永远不会出现。
for db in "${SPLIT_DBS[@]}"; do
  exists="$(psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" -tAc \
    "SELECT 1 FROM pg_database WHERE datname='${db}'" | tr -d '[:space:]')"
  if [[ "$exists" != "1" ]]; then
    psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" \
      -c "CREATE DATABASE ${db} OWNER mugsun"
  fi
done

# 仅在 GIS 独立库预装 PostGIS、在 AI 独立库预装 pgvector
psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname mugsun_gis \
  -c "CREATE EXTENSION IF NOT EXISTS postgis"

psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname mugsun_ai \
  -c "CREATE EXTENSION IF NOT EXISTS vector"

echo ">> 物理分库初始化完成：已创建 8 个独立域库（合计 10 个物理库）"
