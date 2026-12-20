FROM node:22-bookworm-slim AS client
WORKDIR /src
COPY frontend/package.json frontend/package-lock.json ./
RUN --mount=type=cache,target=/root/.npm npm ci
COPY frontend/index.html frontend/.env.production frontend/vite.config.ts frontend/tsconfig*.json ./
COPY frontend/public/ public/
COPY frontend/src/ src/
RUN npm run build

FROM eclipse-temurin:21-jdk AS server
# Keep the wrapper on the pinned ZIP (without unzip it downloads a tarball).
COPY --from=busybox:1.37.0 /bin/busybox /usr/local/bin/unzip
WORKDIR /src
COPY backend/.mvn .mvn
COPY backend/mvnw backend/pom.xml backend/checkstyle.xml ./
COPY backend/src/main src/main
RUN --mount=type=cache,target=/root/.m2 sh mvnw -B -ntp -DskipTests package

FROM eclipse-temurin:21-jre
WORKDIR /opt/mylife
RUN install -d -o 10001 -g 10001 -m 0750 /var/lib/mylife/media
COPY --from=server /src/target/MyLife-*.jar mylife.jar
COPY --from=client /src/dist/ web/
USER 10001:10001
ENTRYPOINT ["java", "-jar", "mylife.jar"]
