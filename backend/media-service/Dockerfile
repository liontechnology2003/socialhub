FROM eclipse-temurin:25-jdk AS build
WORKDIR /workspace
COPY backend/ ./
RUN chmod +x mvnw && ./mvnw -B -pl media-service -am -DskipTests package

FROM eclipse-temurin:25-jre
WORKDIR /app
RUN groupadd --system appgroup && useradd --system --gid appgroup --uid 10001 appuser
COPY --from=build /workspace/media-service/target/media-service-*.jar /app/app.jar
USER appuser
EXPOSE 8084
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-jar", "/app/app.jar"]
