# syntax=docker/dockerfile:1
FROM maven:3.10.0-eclipse-temurin-26-noble AS build
WORKDIR /workspace
# The official Maven image sets this to a directory path. Maven Wrapper treats
# MAVEN_CONFIG as command-line options, so clear it and use Maven's default
# ~/.m2 configuration directory instead.
ENV MAVEN_CONFIG=""
COPY .mvn/ .mvn/
COPY mvnw .
COPY mvnw.cmd .
COPY pom.xml .
RUN ./mvnw -B -ntp dependency:go-offline
COPY src ./src
RUN ./mvnw -B -ntp verify

FROM eclipse-temurin:25-jre-noble AS runtime
WORKDIR /app
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=70 -XX:+ExitOnOutOfMemoryError" \
    SPRING_OUTPUT_ANSI_ENABLED=never
COPY --from=build --chown=10001:10001 /workspace/target/settlesafe.jar /app/settlesafe.jar
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/settlesafe.jar"]
