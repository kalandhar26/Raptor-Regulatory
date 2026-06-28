FROM eclipse-temurin:21-jdk-alpine AS builder
WORKDIR /build
COPY build.gradle settings.gradle ./
COPY gradle/ gradle/
COPY gradlew ./
RUN chmod +x gradlew && ./gradlew dependencies --no-daemon -q 2>/dev/null || true
COPY src ./src
RUN ./gradlew bootJar --no-daemon -q \
    && java -Djarmode=layertools \
       -jar build/libs/raptor-regulatory-gateway-*.jar extract --destination build/layers

FROM eclipse-temurin:21-jre-alpine AS runtime
RUN addgroup -S raptor && adduser -S raptor -G raptor
WORKDIR /app
COPY --from=builder --chown=raptor:raptor /build/build/layers/dependencies/          ./
COPY --from=builder --chown=raptor:raptor /build/build/layers/spring-boot-loader/    ./
COPY --from=builder --chown=raptor:raptor /build/build/layers/snapshot-dependencies/ ./
COPY --from=builder --chown=raptor:raptor /build/build/layers/application/           ./
RUN mkdir -p /app/logs && chown -R raptor:raptor /app/logs
USER raptor
EXPOSE 8090
ENV JAVA_OPTS="-Xms512m -Xmx1g -XX:+UseG1GC -XX:+UseContainerSupport -XX:MaxRAMPercentage=75.0 \
               -Djava.security.egd=file:/dev/./urandom"
ENTRYPOINT ["sh","-c","java $JAVA_OPTS org.springframework.boot.loader.launch.JarLauncher"]
HEALTHCHECK --interval=30s --timeout=10s --start-period=60s --retries=3 \
  CMD wget -qO- http://localhost:8090/actuator/health | grep -q '"status":"UP"' || exit 1
LABEL maintainer="RAPTOR Platform Team" version="1.0.0" \
      description="RAPTOR Regulatory And Payment Transaction Operations Router"
