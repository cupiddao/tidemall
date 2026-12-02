# syntax=docker/dockerfile:1
FROM maven:3.9-eclipse-temurin-25 AS build
WORKDIR /workspace
COPY platform ./platform
ARG APP
RUN mvn -q -B -f platform/pom.xml -pl apps/${APP} -am -DskipTests package

FROM eclipse-temurin:25-jre-alpine
ARG APP
RUN addgroup -S app && adduser -S app -G app
WORKDIR /app
COPY --from=build /workspace/platform/apps/${APP}/target/app.jar /app/app.jar
USER app
EXPOSE 8080
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -Duser.timezone=UTC"
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
