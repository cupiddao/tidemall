# syntax=docker/dockerfile:1
FROM node:22-alpine AS build
RUN corepack enable
WORKDIR /repo
COPY web ./web
ARG APP
RUN cd web && pnpm install --frozen-lockfile && pnpm --filter "@tidemall/${APP}" build

FROM nginx:1.27-alpine
ARG APP
COPY infra/nginx/spa.conf /etc/nginx/conf.d/default.conf
COPY --from=build /repo/web/apps/${APP}/dist /usr/share/nginx/html
RUN sed -i "s#__APP__#${APP}#g" /usr/share/nginx/html/index.html || true
EXPOSE 80
