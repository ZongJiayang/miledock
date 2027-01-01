FROM eclipse-temurin:25-jre
WORKDIR /app
COPY miledock-server/target/miledock-server.jar /app/miledock.jar
USER 10001:10001
EXPOSE 10088
ENTRYPOINT ["java","-jar","/app/miledock.jar"]
