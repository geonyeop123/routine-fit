# 루틴핏 서버 이미지. 빌드는 빌드 플랫폼에서, 실행 이미지는 대상 플랫폼용 JRE를 쓴다.
FROM --platform=$BUILDPLATFORM eclipse-temurin:21-jdk AS build
WORKDIR /src
COPY gradlew settings.gradle.kts build.gradle.kts ./
COPY gradle ./gradle
RUN ./gradlew --no-daemon dependencies > /dev/null
COPY src ./src
RUN ./gradlew --no-daemon bootJar \
 && cp "$(ls build/libs/*.jar | grep -v -- '-plain.jar' | head -n 1)" /app.jar

FROM eclipse-temurin:21-jre
COPY --from=build /app.jar /app.jar
USER 65534:65534
EXPOSE 8080
ENTRYPOINT ["java","-jar","/app.jar"]
