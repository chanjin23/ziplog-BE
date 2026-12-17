# api·batch 공용 이미지 (SDD-005 D3). compose 가 build arg MODULE 로 실행할 jar 를 고른다
# 빌드 단계는 두 서비스가 같아서 한 번만 빌드되고 캐시를 같이 쓴다

FROM eclipse-temurin:21-jdk AS build
WORKDIR /src
# 의존성 캐시: 빌드 스크립트가 안 바뀌면 이 층을 재사용한다
COPY gradlew settings.gradle build.gradle ./
COPY gradle gradle
COPY ziplog-db/build.gradle ziplog-db/
COPY ziplog-api/build.gradle ziplog-api/
COPY ziplog-batch/build.gradle ziplog-batch/
RUN ./gradlew --no-daemon dependencies > /dev/null
COPY ziplog-db ziplog-db
COPY ziplog-api ziplog-api
COPY ziplog-batch ziplog-batch
# 테스트는 CI(PR) 에서 돈다. 이미지 빌드에는 DB 가 없다
RUN ./gradlew --no-daemon :ziplog-api:bootJar :ziplog-batch:bootJar -x test

FROM eclipse-temurin:21-jre
ARG MODULE
RUN useradd --system --no-create-home ziplog
WORKDIR /app
COPY --from=build /src/${MODULE}/build/libs/${MODULE}-0.0.1-SNAPSHOT.jar app.jar
USER ziplog
ENV TZ=Asia/Seoul
ENTRYPOINT ["java", "-jar", "app.jar"]
