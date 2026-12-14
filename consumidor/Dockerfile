FROM eclipse-temurin:22-jdk AS buildstage

RUN apt-get update && apt-get install -y maven

WORKDIR /app

COPY pom.xml .
COPY src /app/src

RUN mvn clean package -DskipTests

FROM eclipse-temurin:22-jre

WORKDIR /app

COPY --from=buildstage /app/target/microservicio-1.0.0.jar /app/app.jar

EXPOSE 8080

CMD ["java", "-Xms64m", "-Xmx256m", "-jar", "/app/app.jar"]