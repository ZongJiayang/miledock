FROM eclipse-temurin:25-jre
WORKDIR /app
COPY miledock-server/target/miledock-server-1.0.0-SNAPSHOT.jar /app/miledock.jar
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java","-jar","/app/miledock.jar"]
