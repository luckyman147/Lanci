# One image recipe for every Spring Boot service. Build from the repository root:
#   docker build -t lanci/identity-service:dev .
#   docker build --build-arg MODULE=marketplace-service --build-arg PORT=8083 -t lanci/marketplace-service:dev .
ARG MODULE=identity-service
FROM maven:3.9.9-eclipse-temurin-21 AS build
ARG MODULE
WORKDIR /workspace
COPY pom.xml ./
COPY platform-lib/pom.xml platform-lib/
COPY identity-service/pom.xml identity-service/
COPY marketplace-service/pom.xml marketplace-service/
COPY notification-service/pom.xml notification-service/
RUN mvn -B -q -pl ${MODULE} -am dependency:go-offline
COPY platform-lib platform-lib
COPY identity-service identity-service
COPY marketplace-service marketplace-service
COPY notification-service notification-service
RUN mvn -B -q -pl ${MODULE} -am -DskipTests package

FROM eclipse-temurin:21.0.5_11-jre
RUN groupadd --system lanci && useradd --system --gid lanci --no-create-home lanci
WORKDIR /app
ARG MODULE
ARG PORT=8081
# WITH_OCR=true adds Tesseract (French, Arabic, English) for the card check of the identity service
ARG WITH_OCR=false
RUN if [ "$WITH_OCR" = "true" ]; then \
      apt-get update && apt-get install -y --no-install-recommends tesseract-ocr tesseract-ocr-fra tesseract-ocr-ara tesseract-ocr-eng \
      && rm -rf /var/lib/apt/lists/*; \
    fi
ENV PORT=${PORT}
COPY --from=build /workspace/${MODULE}/target/${MODULE}-*.jar app.jar
# a volume mounted here keeps its owner, so the service can write encrypted documents in local mode
RUN mkdir -p /data/identity-documents /data/portfolio-images && chown lanci:lanci /data/identity-documents /data/portfolio-images
USER lanci
EXPOSE ${PORT}
HEALTHCHECK --interval=30s --timeout=3s --start-period=40s --retries=3 \
  CMD ["bash", "-c", "exec 3<>/dev/tcp/127.0.0.1/${PORT:-8081} && echo -e 'GET /actuator/health HTTP/1.0\\r\\n\\r\\n' >&3 && grep -q UP <&3"]
ENTRYPOINT ["java", "-jar", "/app/app.jar"]
