ARG NODE_IMAGE=node:22-bookworm-slim
ARG CADDY_IMAGE=caddy:2-alpine

FROM ${NODE_IMAGE} AS build
WORKDIR /src
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci
COPY frontend/ ./
ARG VITE_SUPPORT_EMAIL
RUN npm run build

FROM ${CADDY_IMAGE}
COPY deploy/Caddyfile /etc/caddy/Caddyfile
COPY --from=build /src/dist/ /srv/
