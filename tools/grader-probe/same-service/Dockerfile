# Same-service test for grader.md, section 5.1. Not a production image.
# The backend and the grader probe in one container, each as its own Unix user.
# Build context: the repository root.
FROM eclipse-temurin:25-jdk AS backend
WORKDIR /src
COPY backend/ ./
RUN chmod +x mvnw && ./mvnw -q -B -DskipTests package \
 && cp target/*.jar /tmp/app.jar

FROM node:22-bookworm-slim AS pyodide
WORKDIR /build
RUN npm pack pyodide@314.0.8 --silent \
 && tar -xzf pyodide-314.0.8.tgz \
 && mv package /pyodide

FROM denoland/deno:2.9.6
COPY --from=eclipse-temurin:25-jre /opt/java/openjdk /opt/java/openjdk
COPY --from=pyodide /pyodide /opt/pyodide
COPY tools/grader-probe/child.js tools/grader-probe/snap_make.js tools/grader-probe/server.js \
     tools/grader-probe/calibration.json /opt/grader/
# The same snapshot step as the probe; then a user for the backend (the probe runs as deno, uid 1993).
RUN mkdir -p /opt/grader/empty \
 && deno run --no-prompt --allow-read=/opt/pyodide --allow-write=/opt/grader/pyodide.snapshot \
      /opt/grader/snap_make.js /opt/pyodide /opt/grader/pyodide.snapshot \
 && chmod -R a+rX /opt/pyodide /opt/grader \
 && useradd --uid 10001 --no-create-home --shell /usr/sbin/nologin backend
COPY --from=backend /tmp/app.jar /opt/backend/app.jar
COPY tools/grader-probe/same-service/start.sh /start.sh
# The stand-in's JVM options. Override JAVA_OPTS to try a smaller JVM.
ENV JAVA_OPTS="-XX:+UseSerialGC -XX:MaxRAMPercentage=70 -Xss512k -XX:+ExitOnOutOfMemoryError"
EXPOSE 10000
CMD ["/bin/bash", "/start.sh"]
