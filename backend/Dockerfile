# syntax=docker/dockerfile:1

# ---- build: JDK + Maven wrapper; tests run in CI, not here ----
    FROM eclipse-temurin:21-jdk AS build
    WORKDIR /src
    COPY .mvn/ .mvn/
    COPY mvnw pom.xml ./
    RUN --mount=type=cache,target=/root/.m2 ./mvnw -B -q dependency:go-offline
    COPY src/ src/
    RUN --mount=type=cache,target=/root/.m2 ./mvnw -B -q -DskipTests package && cp target/*.jar /app.jar
    
    # ---- run: JRE only, non-root ----
    FROM eclipse-temurin:21-jre
    RUN useradd --system --uid 10001 --no-create-home pharmaplus
    WORKDIR /app
    COPY --from=build /app.jar app.jar
    USER 10001
    ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError"
    EXPOSE 8080
    ENTRYPOINT ["java", "-jar", "/app/app.jar"]