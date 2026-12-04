# syntax=docker/dockerfile:1
FROM node:22-alpine AS build
RUN corepack enable
WORKDIR /repo
COPY web ./web
ARG APP
ARG VITE_API_BASE_URL=/api/app/v1
ARG VITE_WALLETCONNECT_PROJECT_ID=
ARG VITE_CDN_BASE_URL=
ARG VITE_MERCHANT_CONSOLE_URL=
ENV VITE_API_BASE_URL=$VITE_API_BASE_URL \
    VITE_WALLETCONNECT_PROJECT_ID=$VITE_WALLETCONNECT_PROJECT_ID \
    VITE_CDN_BASE_URL=$VITE_CDN_BASE_URL \
    VITE_MERCHANT_CONSOLE_URL=$VITE_MERCHANT_CONSOLE_URL
RUN --mount=type=cache,target=/root/.local/share/pnpm/store \
    cd web && pnpm install --frozen-lockfile && pnpm --filter "@tidemall/${APP}" build

FROM nginx:1.27-alpine
ARG APP
COPY infra/nginx/spa.conf /etc/nginx/conf.d/default.conf
COPY --from=build /repo/web/apps/${APP}/dist /usr/share/nginx/html
RUN sed -i "s#__APP__#${APP}#g" /usr/share/nginx/html/index.html || true
EXPOSE 80
