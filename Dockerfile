# syntax=docker/dockerfile:1
FROM eclipse-temurin:25-jdk-noble AS build
WORKDIR /workspace
COPY .mvn/ .mvn/
COPY mvnw .
COPY pom.xml .
RUN ./mvnw -B -ntp dependency:go-offline
COPY src ./src
RUN ./mvnw -B -ntp verify

FROM eclipse-temurin:25-jre-noble AS runtime
WORKDIR /app
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=70 -XX:+ExitOnOutOfMemoryError"
COPY --from=build --chown=10001:10001 /workspace/target/settlesafe.jar /app/settlesafe.jar
USER 10001:10001
ENTRYPOINT ["java", "-jar", "/app/settlesafe.jar"]

FROM eclipse-temurin:25-jdk-noble AS ch06
WORKDIR /app
COPY --from=build --chown=10001:10001 /workspace/target/settlesafe.jar /app/settlesafe.jar
COPY --chown=10001:10001 labs/ch06-keys-keystores-certificates/run.sh /app/ch06.sh
RUN chmod 0555 /app/ch06.sh
USER 10001:10001
ENTRYPOINT ["bash", "/app/ch06.sh"]

FROM eclipse-temurin:25-jdk-noble AS ch07
WORKDIR /app
COPY --from=build --chown=10001:10001 /workspace/target/settlesafe.jar /app/settlesafe.jar
COPY --chown=10001:10001 labs/ch07-tls-secure-apis/run.sh /app/ch07.sh
RUN chmod 0555 /app/ch07.sh
USER 10001:10001
ENTRYPOINT ["bash", "/app/ch07.sh"]

FROM eclipse-temurin:25-jre-noble AS ch08
WORKDIR /app
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=70 -XX:+ExitOnOutOfMemoryError"
COPY --from=build --chown=10001:10001 /workspace/target/settlesafe.jar /app/settlesafe.jar
USER 10001:10001
ENTRYPOINT ["java", "-jar", "/app/settlesafe.jar", "ch08", "kafka:9092", "/run/kafka-certs/client-trust.p12", "changeit"]

FROM eclipse-temurin:25-jre-noble AS ch09
WORKDIR /app
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=70 -XX:+ExitOnOutOfMemoryError"
COPY --from=build --chown=10001:10001 /workspace/target/settlesafe.jar /app/settlesafe.jar
USER 10001:10001
ENTRYPOINT ["java", "-jar", "/app/settlesafe.jar", "serve"]
