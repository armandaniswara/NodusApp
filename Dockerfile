# Stage 1: Build Spring Boot application JAR
FROM eclipse-temurin:25-jdk-alpine AS build
WORKDIR /app

RUN apk add --no-cache curl unzip

COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN sed -i 's/\r$//' mvnw && chmod +x mvnw
RUN ./mvnw -B dependency:go-offline

COPY src src
RUN ./mvnw -B package -DskipTests

# Stage 2: Minimal JRE runtime image
FROM eclipse-temurin:25-jre-alpine AS runtime
WORKDIR /app

RUN apk upgrade --no-cache
RUN addgroup -S spring && adduser -S spring -G spring
COPY --from=build /app/target/nodus-*.jar /app/app.jar
RUN chown spring:spring /app/app.jar
USER spring:spring

EXPOSE 8080

HEALTHCHECK --interval=15s --timeout=5s --start-period=25s --retries=5 \
  CMD wget -q --spider http://localhost:8080/v3/api-docs || exit 1

ENTRYPOINT ["java", "-jar", "/app/app.jar"]
