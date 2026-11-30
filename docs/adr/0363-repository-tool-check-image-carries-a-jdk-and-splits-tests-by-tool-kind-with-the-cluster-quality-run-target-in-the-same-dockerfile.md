# ADR-0363: 저장소 도구 검사 이미지는 JDK 를 갖추고 도구 디렉터리의 종류로 시험을 가르며, 군집 품질 도구의 실행 target 도 같은 Dockerfile 에 둔다

- 상태: 승인
- 날짜: 2026-11-30
- 근거: [이슈 #302](https://github.com/Theia0382/yozm-news/issues/302) — Java 도구를 더하며 검사 위치의 대안을 견주고 구현(`740427c` · `d0811c8`)
- 관련: [ADR-0100](0100-repository-tool-unit-tests-run-in-one-tools-check-service-and-docs-check-checks-links-only.md)(결과 절 "표준 라이브러리 Python 이 아닌 도구가 생기면 이 이미지에 설치 단계가 필요해진다 — 그 도구를 더하는 때 정한다" — 보충), [ADR-0022](0022-image-targets-per-side-dockerfile-without-run-in-runtime-stage.md)(측별 Dockerfile 하나에 검사 · 실행 target — 따른다), [ADR-0362](0362-cluster-quality-tool-is-one-java-program-reading-json-sample-directories-with-a-port-of-cpython-random.md)(군집 품질 도구)

## 맥락

- 검사 서비스 `tools` 는 이미지 `tools/Dockerfile` 하나로 `tools/` 아래 도구마다 시험을 돌리고, 새 도구는 디렉터리를 더하면 이 검사에 든다(ADR-0100). 도구가 모두 표준 라이브러리 Python 이라 설치 단계가 없었다.
- 군집 품질 도구는 Java 이고 Gradle 로 빌드한다. 운영자가 돌릴 실행 이미지도 필요하다.

## 결정

- **검사 서비스 · 이미지는 `tools` 하나 그대로다.** 이미지는 `python:3-slim` 위에 JDK 를 공식 이미지에서 복사한다 — 패키지 설치 명령이 없다. JDK 태그는 도구의 Gradle toolchain 의 사본이다.
- **도구 디렉터리의 종류로 시험 명령을 가른다.** Gradle 빌드가 있으면 `check`(시험 · Javadoc 형식)와 `installDist` 뒤 실행 스크립트의 `--help`, 없으면 Python `unittest` 다. 어느 쪽이든 실패하면(시험이 없는 도구 포함) 실패다.
- **Gradle wrapper 는 백엔드 것을 쓰고, 의존성은 계층으로 미리 받는다.** 빌드 파일이 그대로면 그 계층을 다시 쓴다. 허용 목록은 Java 빌드 산출물을 다시 뺀다.
- **군집 품질 도구의 실행 이미지는 같은 Dockerfile 의 target `cluster-quality` 다.** 실행 단계에는 복사와 메타데이터만 두고, 사용자는 기반 이미지의 root 다. 검사는 이 target 을 빌드하지 않고 검사 target 의 `--help` 가 같은 설치 결과를 확인한다.

## 결과

- 검사 서비스 · CI 체크 · 필수 체크가 늘지 않는다.
- 한 이미지에 Python 과 JDK 가 든다. 어느 도구가 바뀌어도 복사 계층이 다시 만들어진다(ADR-0100 이 받아들인 결과).
- CI 작업 `tools` 가 JDK 복사 · Gradle 배포판과 의존성 받기 · 컴파일 · 시험을 함께 해, 캐시 없는 첫 빌드가 오래 걸린다. 작업 상한은 그대로 두고 넘으면 올린다.

## 검토한 대안

| 대안 | 기각 이유 |
|---|---|
| 검사 서비스 · 이미지를 도구마다 두고, CI 작업 `tools` 하나가 둘을 돈다 | 체크 이름 · 수는 지키지만 "검사 서비스 하나 · 이미지 하나"(ADR-0100)를 바꾸고 서비스가 는다 |
| 도구마다 검사 서비스와 CI 체크를 둔다 | ADR-0100 이 기각한 대안이다 — 체크 · 필수 체크가 도구마다 늘고 체크 이름이 디렉터리가 아니라 도구를 따른다 |
| 백엔드 Gradle 의 하위 프로젝트로 둔다 | 독립 도구가 백엔드 빌드에 묶이고, 백엔드 검사 이미지에 도구 소스 · 운영 안내를 복사해야 한다 |
