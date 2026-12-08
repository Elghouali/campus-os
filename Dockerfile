FROM maven:3.9.11-eclipse-temurin-21 AS build
WORKDIR /app
ARG MODULE
COPY pom.xml ./
COPY inventory-service/ inventory-service/
COPY reservation-service/ reservation-service/
RUN mvn -B -ntp -pl "$MODULE" -am package -DskipTests

FROM eclipse-temurin:21-jre
# Apply available security updates in the runtime distribution.
RUN apt-get update && apt-get upgrade -y && rm -rf /var/lib/apt/lists/*
WORKDIR /app
ARG MODULE
COPY --from=build /app/${MODULE}/target/*.jar /app/service.jar
USER 10001:10001
ENTRYPOINT ["java", "-jar", "/app/service.jar"]
