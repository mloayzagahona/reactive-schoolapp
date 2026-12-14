FROM eclipse-temurin:17-jre-alpine

# Add the service itself
ARG JAR_FILE
ADD target/${JAR_FILE} /usr/share/schoolapp/app.jar
LABEL email="mloayzagahona@gmail.com" author="Manuel Loayza"
# Matches server.port in src/main/resources/application.yml
EXPOSE 8989

ENTRYPOINT ["java", "-jar", "/usr/share/schoolapp/app.jar"]