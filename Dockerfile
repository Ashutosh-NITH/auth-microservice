# ---------- Build stage ----------
FROM eclipse-temurin:21-jdk-alpine AS build

ARG GPR_USER
ARG GPR_TOKEN
ENV GPR_USER=$GPR_USER
ENV GPR_TOKEN=$GPR_TOKEN

WORKDIR /app
COPY . .
RUN chmod +x gradlew
RUN ./gradlew clean bootJar --no-daemon --refresh-dependencies

# ---------- Runtime stage ----------
FROM eclipse-temurin:21-jre-alpine

WORKDIR /app
COPY --from=build /app/build/libs/*.jar app.jar

EXPOSE 8080

# Tuned for Render's 512MB free-tier RAM, same as weather-service
ENTRYPOINT ["java", "-XX:+UseContainerSupport", "-XX:MaxRAMPercentage=70.0", "-jar", "app.jar"]