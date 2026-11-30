# 저장소 도구 이미지 — target check 는 tools/ 아래 도구마다 시험(compose.check.yaml 의 tools), cluster-quality 는 운영자가 돌리는
# 군집 품질 도구(docs/operations 의 운영 안내). 이미지 내용은 docs/development/infrastructure.md "저장소 도구 검사"
# JAVA_VERSION 은 tools/cluster-quality/build.gradle.kts 의 toolchain 과 같아야 한다 — 다르면 빌드가 실패한다.
ARG JAVA_VERSION=25

FROM eclipse-temurin:${JAVA_VERSION}-jdk AS jdk

# Java 도구 빌드는 빌더 플랫폼에서 돈다 — 설치 결과는 아키텍처와 무관하다.
FROM --platform=$BUILDPLATFORM eclipse-temurin:${JAVA_VERSION}-jdk AS cluster-quality-build
ENV TZ=UTC LANG=C.UTF-8 LC_ALL=C.UTF-8
WORKDIR /workspace
# toolchain 에 맞는 JDK 를 내려받지 않는다 — JDK 는 이 이미지의 것 하나뿐이라 태그와 toolchain 이 다르면 실패한다.
RUN mkdir -p /root/.gradle && echo "org.gradle.java.installations.auto-download=false" > /root/.gradle/gradle.properties
# Gradle wrapper 는 백엔드 것을 쓴다(Gradle 판의 정본 하나)
COPY backend/gradlew backend/
COPY backend/gradle backend/gradle
COPY tools/cluster-quality/settings.gradle.kts tools/cluster-quality/build.gradle.kts tools/cluster-quality/
# 의존성 계층 — 빌드 파일이 그대로면 캐시를 재사용한다. 검증 메타데이터 dry-run 이 시험 구성을 포함한 모든 구성의 jar 를
# 내려받는다(dry-run 이 만든 파일은 지운다).
RUN chmod +x backend/gradlew \
 && backend/gradlew -p tools/cluster-quality help --write-verification-metadata sha256 --dry-run --no-daemon --console=plain > /dev/null \
 && rm -f tools/cluster-quality/gradle/verification-metadata.dryrun.xml
COPY tools/cluster-quality/src tools/cluster-quality/src
RUN backend/gradlew -p tools/cluster-quality installDist --no-daemon --console=plain

# 군집 품질 도구 실행 — 실행 단계에는 복사와 메타데이터만 둔다. 사용자는 기반 이미지의 root 다: 도구는 바인드 마운트한
# 표본 디렉터리에 파일을 쓰고, 숫자 uid 로 돌면 rootless Docker 에서 그 디렉터리에 쓰지 못한다.
FROM eclipse-temurin:${JAVA_VERSION}-jre AS cluster-quality
ENV TZ=UTC LANG=C.UTF-8 LC_ALL=C.UTF-8
COPY --from=cluster-quality-build /workspace/tools/cluster-quality/build/install/cluster-quality /opt/cluster-quality
WORKDIR /data
ENTRYPOINT ["/opt/cluster-quality/bin/cluster-quality"]

# 검사 — Python 위에 JDK 를 공식 이미지에서 복사한다(패키지 설치 명령 없음). Gradle 배포판과 의존성은 빌드 단계의 것을 쓴다.
FROM python:3-slim AS check
ENV TZ=UTC LANG=C.UTF-8 LC_ALL=C.UTF-8 PYTHONDONTWRITEBYTECODE=1 JAVA_HOME=/opt/java/openjdk
ENV PATH="${JAVA_HOME}/bin:${PATH}"
COPY --from=jdk /opt/java/openjdk /opt/java/openjdk
COPY --from=cluster-quality-build /root/.gradle /root/.gradle
WORKDIR /workspace
COPY . .
# 도구 디렉터리마다 시험을 돌리고, 하나라도 실패하면(시험이 없는 도구 포함) 실패로 끝낸다. Gradle 빌드가 있는 도구는 check
# (시험 · Javadoc 형식)와 설치 뒤 실행 스크립트의 --help, 그 밖은 Python unittest 다.
CMD ["sh", "-c", "s=0; for d in tools/*/; do echo \"== $d\"; if [ -f \"${d}build.gradle.kts\" ]; then backend/gradlew -p \"$d\" check installDist --offline --no-daemon --console=plain || s=1; for b in \"${d}\"build/install/*/bin/*; do case \"$b\" in *.bat) ;; *) \"$b\" --help > /dev/null || s=1 ;; esac; done; else python -m unittest discover -s \"$d\" || s=1; fi; done; exit $s"]
