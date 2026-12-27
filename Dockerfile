FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /src
COPY pom.xml .
COPY src/main ./src/main
RUN mvn -B -ntp -DskipTests package

FROM eclipse-temurin:21-jre-alpine
RUN apk --no-cache upgrade && addgroup -S -g 10001 delivery && adduser -S -u 10001 -G delivery delivery
WORKDIR /app
COPY --from=build --chown=10001:10001 /src/target/delivery.jar /app/delivery.jar
COPY --chmod=0555 ops/health.sh /app/health.sh
USER 10001:10001
EXPOSE 8080
HEALTHCHECK --interval=30s --timeout=6s --start-period=60s --retries=3 CMD ["/app/health.sh"]
ENTRYPOINT ["java","-XX:MaxRAMPercentage=60","-XX:+ExitOnOutOfMemoryError","-jar","/app/delivery.jar"]
