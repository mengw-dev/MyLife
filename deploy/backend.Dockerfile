ARG JDK_IMAGE=eclipse-temurin:21-jdk
ARG JRE_IMAGE=eclipse-temurin:21-jre

FROM ${JDK_IMAGE} AS build
# Without unzip, mvnw switches to a tarball that does not match the pinned ZIP checksum.
COPY --from=busybox:1.37.0 /bin/busybox /usr/local/bin/unzip
WORKDIR /src
COPY backend/.mvn .mvn
COPY backend/mvnw backend/pom.xml backend/checkstyle.xml ./
COPY backend/src src
ARG MYLIFE_MAVEN_PROFILE
RUN --mount=type=cache,target=/root/.m2 sh mvnw -B -ntp ${MYLIFE_MAVEN_PROFILE:+-P"$MYLIFE_MAVEN_PROFILE"} -DskipTests package

FROM ${JRE_IMAGE}
ARG MYLIFE_RELEASE_TAG=development
LABEL org.opencontainers.image.revision="${MYLIFE_RELEASE_TAG}"
WORKDIR /opt/mylife
RUN groupadd --system --gid 10001 mylife \
    && useradd --system --uid 10001 --gid mylife --no-create-home mylife \
    && install -d -o mylife -g mylife -m 0750 /var/lib/mylife/media /opt/mylife/logs
COPY --from=build /src/target/MyLife-*.jar /opt/mylife/mylife.jar
USER mylife
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/opt/mylife/mylife.jar"]
