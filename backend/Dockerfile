FROM eclipse-temurin:25-jdk-alpine AS builder
WORKDIR /build
RUN apk add --no-cache maven
ENV MAVEN_OPTS="-Djava.net.preferIPv4Stack=true"
COPY pom.xml .
RUN mvn -B -Dmaven.artifact.threads=2 -Daether.connector.http.retryHandler.count=5 dependency:go-offline
COPY src ./src
RUN mvn -B -Dmaven.artifact.threads=2 -Daether.connector.http.retryHandler.count=5 clean package -DskipTests

FROM eclipse-temurin:25-jre-alpine
WORKDIR /app
RUN addgroup -S spring && adduser -S spring -G spring
COPY --from=builder --chown=spring:spring /build/target/app.jar /app/app.jar
USER spring
EXPOSE 8081
ENTRYPOINT ["java", "-XX:MaxRAMPercentage=75", "-jar", "/app/app.jar"]
