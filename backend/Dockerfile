# ---------- Build: compiles the jar (the tests run in the CI, not here) ----------
FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /build

# Dependencies first: this layer stays cached as long as pom.xml does not change.
COPY pom.xml .
RUN mvn -B -q dependency:go-offline

COPY src ./src
RUN mvn -B -q package -DskipTests \
    && cp target/backend-*.jar app.jar

# ---------- Run: a JRE only, under a user without rights ----------
FROM eclipse-temurin:17-jre-alpine
WORKDIR /app

RUN addgroup -S app && adduser -S app -G app
COPY --from=build --chown=app:app /build/app.jar app.jar
USER app

EXPOSE 8080
# The JVM follows the memory given to the container.
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "app.jar"]
