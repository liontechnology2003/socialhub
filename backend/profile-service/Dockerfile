FROM eclipse-temurin:25-jdk AS build
WORKDIR /workspace
COPY backend/ ./
RUN chmod +x mvnw && ./mvnw -B -pl profile-service -am -DskipTests package

FROM eclipse-temurin:25-jre
WORKDIR /app
RUN groupadd --system appgroup && useradd --system --gid appgroup --uid 10001 appuser
COPY --from=build /workspace/profile-service/target/profile-service-*.jar /app/app.jar
USER appuser
EXPOSE 8082
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75.0", "-jar", "/app/app.jar"]
