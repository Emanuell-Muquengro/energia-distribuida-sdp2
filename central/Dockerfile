# Imagem de execução: só o JRE + o JAR gerado por "mvn package"
FROM eclipse-temurin:21-jre
WORKDIR /app
COPY target/central-1.0.0.jar app.jar
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
