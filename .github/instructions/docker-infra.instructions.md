---
description: "Use when editing Dockerfiles, docker-compose, Nginx or GitHub Actions workflows (build, deploy, secrets, healthchecks)."
applyTo: ["infra/**", ".github/workflows/**"]
---
# 容器与流水线规范

- 镜像：多阶段构建；运行阶段使用 `eclipse-temurin:25-jre-alpine` / `nginx:alpine`；非 root 用户。
- 每个服务必须有 `healthcheck`，依赖服务用 `depends_on: { condition: service_healthy }`。
- 端口只在开发环境暴露；生产由 Nginx 统一入口，后端端口不对外。
- 环境变量通过 `.env`（本地）或 CI Secrets 注入；**禁止**把密钥写进镜像、compose 或仓库。
- Compose 中所有持久化卷命名清晰（`pgdata`、`redisdata`、`miniodata`），并配置重启策略。
- CI：`lint → test → build → image scan → push`；PR 必须跑后端 `mvn verify`、前端 `pnpm build`、`forge test`。
- 版本固定到主版本（`postgres:16-alpine`），不使用 `latest`。
