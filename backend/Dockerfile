# -------- 1) Build the application --------
FROM maven:3.9.6-eclipse-temurin-21@sha256:8d63d4c1902cb12d9e79a70671b18ebe26358cb592561af33ca1808f00d935cb AS builder

WORKDIR /app

# Copy pom.xml and download dependencies first (faster builds)
COPY pom.xml .
RUN mvn -q dependency:go-offline

# Copy source code and build
COPY src ./src
ARG SOURCE_DATE_EPOCH=315532800
RUN mvn -q clean package -DskipTests=true -Dmaven.test.skip=true \
    -Dproject.build.outputTimestamp="$SOURCE_DATE_EPOCH"

# -------- 2) Run the application (lighter image) --------
FROM eclipse-temurin:21-jre@sha256:29a28010cbba870b62ada5c495c258393aef8476c9ba886059de4901024bbd6b
WORKDIR /app

# Active le profil "prod" par défaut dans le conteneur
ENV SPRING_PROFILES_ACTIVE=prod

# Copy the jar from the builder stage
COPY --from=builder /app/target/*.jar app.jar

EXPOSE 8080

# Run the Spring Boot application
ENTRYPOINT ["java", "-Xmx350m", "-XX:TieredStopAtLevel=1", "-XX:+UseSerialGC", "--enable-preview", "-jar", "app.jar"]
