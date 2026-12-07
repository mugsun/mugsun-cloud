# 独立业务微服务扩展模板（mugsun-biz-demo）

演示如何基于 `mugsun-cloud` 开发一个独立的业务微服务，不修改平台源码即可接入统一登录、多租户、数据权限、Nacos 注册配置、动态网关路由与跨服务内部调用。

## 1. 先安装平台底座到本地 Maven 仓库

在 `mugsun-cloud` 仓库根目录执行一次：

```bash
./mvnw -B -pl mugsun-cloud-common,mugsun-cloud-service-api/mugsun-cloud-system-api -am install -DskipTests
```

## 2. 编译与启动业务服务

```bash
cd examples/mugsun-cloud-biz-template
../../mvnw -B package -DskipTests
java -jar target/mugsun-biz-demo.jar --spring.profiles.active=dev
```

## 3. 在 Nacos 添加动态路由（无需重启网关）

开启 `MUGSUN_GATEWAY_DYNAMIC_ROUTES=true` 后，在 Nacos 发布 `mugsun-gateway-routes.yaml`：

```yaml
routes:
  - id: mugsun-biz-demo
    uri: lb://mugsun-biz-demo
    predicates:
      - Path=/biz/demo/**
```

客户端即可经网关访问 `GET /biz/demo/profile`，自动复用平台令牌与租户隔离，并在 `mugsun-system` 短暂不可用时平滑降级。
