# Build context is the repository root (the .proto contract lives in /proto, shared with the API).
FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app/analytics
COPY analytics/pom.xml .
RUN mvn -q -B dependency:go-offline
COPY proto /app/proto
COPY analytics/src ./src
RUN mvn -q -B package -DskipTests

FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
RUN addgroup -S -g 10001 app && adduser -S -u 10001 -G app app
COPY --from=build /app/analytics/target/reeldesk-analytics-*.jar app.jar
USER 10001
EXPOSE 8090 9090
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
