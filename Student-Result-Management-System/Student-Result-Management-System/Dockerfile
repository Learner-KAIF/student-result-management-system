FROM eclipse-temurin:21-jdk

WORKDIR /app
COPY StudentResult.java .
RUN javac --add-modules jdk.httpserver StudentResult.java

ENV PORT=10000
EXPOSE 10000
CMD ["java", "--add-modules", "jdk.httpserver", "StudentResult"]
