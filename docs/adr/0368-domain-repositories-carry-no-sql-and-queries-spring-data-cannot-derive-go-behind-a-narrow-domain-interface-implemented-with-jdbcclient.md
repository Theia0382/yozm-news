# ADR-0368: `domain` 저장소 인터페이스에는 SQL 문을 두지 않고, Spring Data 가 표현하지 못하는 질의는 `domain` 의 좁은 인터페이스 뒤 `adapter` 의 `JdbcClient` 가 맡는다

- 상태: 승인
- 날짜: 2026-12-01
- 근거: [이슈 #296](https://github.com/Theia0382/yozm-news/issues/296) — `domain` 의 Spring Data 저장소 아홉에 SQL 문(`@Query`)이 27개 있었다. 구현 커밋 `7d7b5c1` · `d7b33da` · `c856098` · `d236e83` · `b5a1949` · `5853c93`
- 관련: [ADR-0013](0013-architecture-patterns.md)(보충 — "저장소 인터페이스는 `domain`에 둔다"의 그 인터페이스에 무엇을 두는가), [ADR-0014](0014-spring-data-jdbc.md)(보충 — "조회 SQL은 각 모듈의 `adapter/out/persistence`"에 잠금 · 쓰기 SQL 을 더한다), [ADR-0037](0037-domain-may-use-non-replaceable-framework-types.md)(`domain` 이 `@Lock` · `Limit` 같은 Spring Data 타입을 쓰는 근거)

## 맥락

- [ADR-0013](0013-architecture-patterns.md)은 영속성을 포트로 감싸지 않고 Spring Data JDBC 저장소 인터페이스를 `domain` 에 둔다. [ADR-0014](0014-spring-data-jdbc.md)는 조회 SQL 을 `adapter/out/persistence` 에 둔다. 저장소 인터페이스에 SQL 문을 둘지는 정하지 않았다.
- 그래서 행 잠금 · 표 잠금 · 버전을 올리지 않는 `update` · `insert … on conflict` · 집계가 `domain` 저장소에 SQL 문으로 섞였고, 같은 모듈의 다른 PostgreSQL 전용 SQL 은 `adapter/out/persistence` 의 `JdbcClient` 구현에 있었다.
- Spring Data JDBC 4.1 의 파생 쿼리는 `@Lock` 을 받는다 — PostgreSQL 에서 `PESSIMISTIC_WRITE` 는 `FOR UPDATE OF <표>`, `PESSIMISTIC_READ` 는 `FOR SHARE OF <표>` 다. 동적 `Limit` 인자도 받는다. 아래는 표현하지 못한다.
  - `FOR KEY SHARE` · 표 잠금 · `update` · `insert` · `group by` 집계 · aggregate 의 속성이 아닌 칸
  - `byte[]` 칸을 조건으로 쓰기 — 다중 값 속성이라 기동 때 거부한다
  - id 칸만 읽기 — DTO 프로젝션은 고른 칸만 읽어도 행을 먼저 aggregate 생성자로 만들어, 고르지 않은 칸의 null 을 거부하는 aggregate 에서 실패한다

## 결정

- **`domain` 저장소 인터페이스에는 SQL 문을 두지 않는다.** Spring Data 저장소에는 `CrudRepository` 상속 · 파생 쿼리 · `@Lock` 만 둔다. 행을 잠가 aggregate 를 읽는 것은 `@Lock(PESSIMISTIC_WRITE)` 파생 쿼리(`findLocked…By…`)다.
- **Spring Data 가 표현하지 못하는 질의는 `domain` 에 좁은 인터페이스를 두고 `adapter/out/persistence` 의 `Jdbc*` 클래스가 `JdbcClient` 로 구현한다.** SQL 문은 PostgreSQL 전용 기능을 그대로 쓴다 — 데이터베이스를 추상화하는 결정이 아니다.
- **봉인 시험 `DomainRepositoryQueryTests`(ArchUnit)가 `domain` 패키지 메서드의 `@Query` · `@Modifying` 을 막는다.**

## 결과

- SQL 문은 `adapter/out/persistence` 에만 있다. `domain` 은 무엇을 읽고 잠그는지를 메서드 이름과 인터페이스로 말한다.
- 같은 aggregate 를 Spring Data 저장소와 좁은 인터페이스 둘로 다루는 유스케이스가 생긴다 — 예: 리포트의 상태 저장소와 시작 기록(`ReportStartRecords`).
- id 만 돌려주던 잠금 둘(자격 · 소스)은 잠그고 aggregate 를 읽는 파생 쿼리가 됐다. 부르는 곳이 모두 잠근 직후 같은 aggregate 를 다시 읽고 있어, 읽는 데이터의 합은 같고 질의는 하나로 준다.
- 잠금의 모드는 경합 시험이 지킨다. 대부분은 다른 연결의 `NOWAIT` 문장으로 가르고, 리포트 행 잠금은 같은 리포트의 생성 작업 둘을 함께 돌리는 시험이 가른다.

## 검토한 대안

| 대안 | 기각 이유 |
|---|---|
| Spring Data 저장소 조각(custom fragment) — 저장소가 조각 인터페이스를 상속하고 `…Impl` 클래스가 구현한다 | 부르는 쪽은 그대로지만 구현을 이름 규약으로 찾는 결선이 코드에 드러나지 않고, 이 코드베이스에 쓰는 곳이 없던 새 꼴이다. `domain` 인터페이스와 `Jdbc*` 구현은 이미 여러 모듈의 꼴이다 |
| 저장소의 `@Query` 를 그대로 둔다 | 한 모듈의 SQL 이 `domain` 과 `adapter` 두 계층에 갈린다 |
| id 만 읽는 질의를 DTO 프로젝션 파생 쿼리로 바꾼다 | 위 "맥락"대로 null 을 거부하는 aggregate 에서 실패한다 |
