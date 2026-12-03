FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /src
COPY pom.xml .
COPY src src
RUN mvn -B clean verify
FROM eclipse-temurin:17-jre
WORKDIR /app
RUN mkdir /data && chown 10001:10001 /data
COPY --from=build /src/target/usuarios-1.0.jar /app/usuarios.jar
USER 10001
ENV DATA_DIR=/data
EXPOSE 8080
ENTRYPOINT ["java","-jar","/app/usuarios.jar"]
