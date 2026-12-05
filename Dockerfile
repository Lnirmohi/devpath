FROM node:24-alpine AS frontend
WORKDIR /src
RUN npm install -g pnpm@12.21.0
COPY frontend/package.json frontend/pnpm-lock.yaml ./
RUN pnpm install --frozen-lockfile
COPY frontend/ ./
RUN pnpm build

FROM eclipse-temurin:25-jdk AS backend
WORKDIR /src
COPY backend/ ./
COPY --from=frontend /src/dist/ src/main/resources/static/
# Memory is capped so the build fits on small machines.
RUN ./gradlew bootJar --no-daemon --console=plain --max-workers=2 -Dorg.gradle.jvmargs=-Xmx768m

FROM eclipse-temurin:25-jre
WORKDIR /app
COPY --from=backend /src/build/libs/*.jar app.jar
USER 1000
# Sized for a 512 MB instance.
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=60 -XX:+UseSerialGC -Xss512k"
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
