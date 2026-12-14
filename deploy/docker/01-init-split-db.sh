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

for db in "${SPLIT_DBS[@]}"; do
  psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" \
    -c "SELECT 'CREATE DATABASE ${db} OWNER mugsun' WHERE NOT EXISTS (SELECT FROM pg_database WHERE datname = '${db}')\gexec"
done

# 仅在 GIS 独立库预装 PostGIS、在 AI 独立库预装 pgvector
psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname mugsun_gis \
  -c "CREATE EXTENSION IF NOT EXISTS postgis"

psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname mugsun_ai \
  -c "CREATE EXTENSION IF NOT EXISTS vector"

echo ">> 物理分库初始化完成：已创建 8 个独立域库（合计 10 个物理库）"
