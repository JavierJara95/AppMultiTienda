FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /src
COPY pom.xml .
COPY src src
RUN mvn -B clean verify
FROM eclipse-temurin:17-jre
WORKDIR /app
COPY --from=build /src/target/reportes-1.0.jar /app/reportes.jar
USER 10001
EXPOSE 8081
ENTRYPOINT ["java","-jar","/app/reportes.jar"]
