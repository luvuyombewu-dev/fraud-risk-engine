# Build the Spring Boot executable with the repository's pinned Maven Wrapper.
FROM eclipse-temurin:21-jdk-alpine AS build

RUN apk add --no-cache curl

WORKDIR /workspace

COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN chmod +x mvnw && ./mvnw --batch-mode --no-transfer-progress dependency:go-offline

COPY src/ src/
RUN ./mvnw --batch-mode --no-transfer-progress -DskipTests package

# Runtime image contains only a JRE and runs as a dedicated non-root user.
FROM eclipse-temurin:21-jre-alpine AS runtime

RUN addgroup -S -g 10001 app \
    && adduser -S -D -H -u 10001 -G app app

WORKDIR /app

COPY --from=build --chown=10001:10001 \
    /workspace/target/fraud-risk-engine-0.0.1-SNAPSHOT.jar \
    /app/app.jar

USER 10001:10001

ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75.0 -XX:+ExitOnOutOfMemoryError"

EXPOSE 8081

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
