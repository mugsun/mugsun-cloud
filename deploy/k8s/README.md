# Kubernetes（Helm）生产部署

本目录提供面向生产集群的 Helm Chart（`helm/mugsun-cloud`），覆盖全部 14 个服务、零停机滚动升级、非 root 安全上下文、HPA 弹性伸缩、PDB 高可用保护与 Ingress 入口。

## 1. 先创建密钥 Secret

口令和密钥不写进 `values.yaml`，先在目标命名空间创建 Secret（字段以 `docs/deployment.md` 为准）：

```bash
kubectl create namespace mugsun

kubectl -n mugsun create secret generic mugsun-cloud-secrets \
  --from-literal=JDBC_USER='mugsun' \
  --from-literal=JDBC_PASSWORD='<强口令>' \
  --from-literal=REDIS_PASSWORD='<强口令>' \
  --from-literal=MUGSUN_NACOS_USERNAME='mugsun-app' \
  --from-literal=MUGSUN_NACOS_PASSWORD='<强口令>' \
  --from-literal=MUGSUN_INNER_SECRET="$(openssl rand -hex 32)" \
  --from-literal=MUGSUN_INIT_PASSWORD='<首次管理员口令>'
```

## 2. 安装或升级

```bash
helm upgrade --install mugsun deploy/k8s/helm/mugsun-cloud \
  -n mugsun \
  --set external.nacosAddr=nacos.infra.svc.cluster.local:8848 \
  --set external.jdbcUrl=jdbc:postgresql://pg.infra.svc.cluster.local:5432/mugsun \
  --set external.redisHost=redis.infra.svc.cluster.local \
  --set ingress.host=admin.example.com
```

## 3. 按需裁剪可选服务

`gis`、`track`、`ai`、`admin` 均可按需关闭：

```bash
helm upgrade --install mugsun deploy/k8s/helm/mugsun-cloud -n mugsun \
  --set services.gis.enabled=false \
  --set services.track.enabled=false \
  --set services.ai.enabled=false
```

## 4. 灰度发布（Lane）

在集群中部署带 `MUGSUN_LANE=canary` 的灰度 Deployment，并在 Nacos 发布 `mugsun-gateway-lanes.yaml` 规则，网关与跨服务 `/inner` 调用会自动按灰度标记路由。
