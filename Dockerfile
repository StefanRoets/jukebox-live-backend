# Stage 1: build the backend
FROM eclipse-temurin:21-jdk-alpine AS build
RUN apk add --no-cache bash
WORKDIR /build
COPY gradlew settings.gradle build.gradle ./
COPY gradle/ ./gradle/
COPY src ./src/
RUN chmod +x gradlew
RUN ./gradlew build -x test --no-daemon

# Stage 2: run the backend
FROM eclipse-temurin:21-jre-alpine
WORKDIR /app
COPY --from=build /build/build/libs/*.jar app.jar
RUN addgroup -S spring && adduser -S spring -G spring
USER spring:spring
EXPOSE 8082
ENTRYPOINT ["java", "-jar", "app.jar"]
