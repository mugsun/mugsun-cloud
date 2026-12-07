# 提交信息规范

采用 [Conventional Commits](https://www.conventionalcommits.org/zh-hans/)，主题使用中文，不使用 emoji 与 gitmoji。

## 格式

```
<type>(<scope>): <主题>

<正文，可选>

<脚注，可选>
```

- `type` 与 `scope` 用英文小写，`scope` 可省略
- 主题不超过 50 字，使用陈述语气说明本次改动，句末不加句号
- 正文与脚注同主题之间各空一行

## type 取值

| type | 用途 |
| --- | --- |
| `feat` | 新增功能 |
| `fix` | 修复缺陷 |
| `perf` | 性能优化 |
| `refactor` | 重构，不改变外部行为 |
| `docs` | 文档 |
| `test` | 测试 |
| `build` | 构建脚本与依赖 |
| `ci` | 持续集成配置 |
| `chore` | 杂项，如版本号、配置调整 |
| `revert` | 回滚既有提交 |
