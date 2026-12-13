ARG NODE_IMAGE=node:22-bookworm-slim
ARG NGINX_IMAGE=nginx:1.30.9-alpine

FROM ${NODE_IMAGE} AS build
WORKDIR /src
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci
COPY frontend/index.html frontend/.env.production frontend/vite.config.ts frontend/tsconfig*.json ./
COPY frontend/public/ public/
COPY frontend/src/ src/
ARG VITE_SUPPORT_EMAIL
RUN npm run build

FROM ${NGINX_IMAGE} AS web
ARG MYLIFE_RELEASE_TAG=development
LABEL org.opencontainers.image.revision="${MYLIFE_RELEASE_TAG}"
USER root
RUN rm /etc/nginx/conf.d/default.conf
COPY deploy/nginx/site.conf deploy/nginx/proxy.conf /etc/nginx/snippets/
COPY deploy/nginx/00-access-log.conf deploy/nginx/static-cache.conf /etc/nginx/conf.d/
COPY --from=build /src/dist/ /usr/share/nginx/html/

FROM web AS cluster
COPY deploy/nginx/cluster.conf /etc/nginx/conf.d/cluster.conf

FROM web AS production
COPY deploy/nginx/http.conf.template /etc/nginx/templates/
COPY deploy/nginx/https.conf.template /etc/nginx/
COPY --chmod=755 deploy/nginx/configure-https.sh /docker-entrypoint.d/30-configure-https.sh
