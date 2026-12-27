FROM maven:3.9-eclipse-temurin-21 AS build
WORKDIR /app

# Copy pom and install AI-Synapse SDK locally
COPY pom.xml .
COPY libs/aisynapse-sdk-java-1.0.0.jar ./aisynapse-sdk-java-1.0.0.jar
RUN --mount=type=cache,target=/root/.m2 mvn install:install-file -Dfile=aisynapse-sdk-java-1.0.0.jar -DgroupId=com.aisynapse -DartifactId=aisynapse-sdk-java -Dversion=1.0.0 -Dpackaging=jar && mvn dependency:go-offline -B

# Copy source code and build (bust: p2-p3-replenish-20260719)
COPY src ./src
RUN --mount=type=cache,target=/root/.m2 mvn package -DskipTests

FROM eclipse-temurin:21-jre-jammy
WORKDIR /app
RUN apt-get update && apt-get install -y curl && rm -rf /var/lib/apt/lists/*
COPY --from=build /app/target/*.jar app.jar
EXPOSE 8088
ENTRYPOINT ["java", "-jar", "app.jar"]
