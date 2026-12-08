FROM maven:3.10.0-eclipse-temurin-27 AS build
WORKDIR /app
ARG MODULE
COPY pom.xml ./
COPY inventory-service/ inventory-service/
COPY reservation-service/ reservation-service/
RUN --mount=type=cache,id=campus-maven,target=/root/.m2/repository,sharing=locked \
    set -eu; for attempt in 1 2 3; do \
      if mvn -B -ntp -U -pl "$MODULE" -am package -DskipTests >/tmp/maven-build.log 2>&1; then cat /tmp/maven-build.log; rm /tmp/maven-build.log; exit 0; fi; \
      cat /tmp/maven-build.log; \
      if [ "$attempt" = 3 ] || ! grep -Eq "429|Too Many Requests" /tmp/maven-build.log; then exit 1; fi; \
      sleep "$((attempt * 30))"; \
    done

FROM eclipse-temurin:21-jre
# Apply available security updates in the runtime distribution.
RUN apt-get update && apt-get upgrade -y && rm -rf /var/lib/apt/lists/*
WORKDIR /app
ARG MODULE
COPY --from=build /app/${MODULE}/target/*.jar /app/service.jar
USER 10001:10001
ENTRYPOINT ["java", "-jar", "/app/service.jar"]
