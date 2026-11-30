# ADR-0367: 사건의 값 규칙과 활성 키 풀기는 `tag` 가 기사 묶음의 공개 조회로 낸다

- 상태: 승인
- 날짜: 2026-11-30
- 근거: [이슈 #307](https://github.com/Theia0382/yozm-news/issues/307) — 관심도가 `user` 로 가면 노출 사건의 주제를 `user` 도 센다. 구현 커밋 `f7b8c4f`
- 관련: [ADR-0261](0261-event-topics-and-regions-are-keys-on-at-least-half-of-evaluated-members-importance-is-the-maximum-and-digest-counts-them-at-query-time.md)(부분 대체 — 결정 "저장하지 않고 `digest` 가 읽을 때 센다"의 세는 모듈과 규칙의 정본), [ADR-0366](0366-interest-is-computed-by-user-and-digest-answers-exposures-through-an-interface-declared-by-user.md)(같은 이슈 — 관심도의 자리)

## 맥락

- 사건의 값은 주제 · 지역(평가 있는 소속 기사 절반 이상에 붙은 키) · 중요도(최대) · `low_confidence`(모두일 때)다. 사용자 · 기간과 무관한 공유 값이고, [ADR-0261](0261-event-topics-and-regions-are-keys-on-at-least-half-of-evaluated-members-importance-is-the-maximum-and-digest-counts-them-at-query-time.md)이 `digest` 의 `domain` 에 두었다. 기사 평가의 키를 계보 표로 활성 키로 푸는 일도 `digest` 에 있었다.
- 관심도가 `user` 로 가면([ADR-0366](0366-interest-is-computed-by-user-and-digest-answers-exposures-through-an-interface-declared-by-user.md)) 노출 사건의 주제를 `user` 도 센다. 사용자 모듈 둘이 같은 규칙을 갖거나, 한쪽이 다른 쪽에 되물어야 한다.
- `event` 는 소속 기사의 `tag` 중요도로 기간 집계를 내지만 태그 키 · 계보 · 활성 버전은 다루지 않는다. 계보 표와 기사 평가의 주인은 `tag` 다.

## 결정

- **사건의 값 규칙(몫 · 최대 · `low_confidence`)과 활성 키 풀기의 정본은 `tag` 한 곳이다.** 공개 조회 `ActiveEvaluations` 가 기사의 평가를 활성 키로 풀어 내고(`of`), 부르는 쪽이 정한 묶음 키마다의 기사를 받아 묶음의 값을 낸다(`groupFacts`).
- **사건 → 소속 기사는 부르는 쪽이 `event` 에서 읽어 넘긴다.** `tag` 는 사건을 모르고 묶음 키를 일반 타입으로 받는다. `event` 는 태그 키를 모른 채 남는다.
- **맞출 활성 버전이 어긋나면 빈 값이고, 처음부터 다시 하는 전체 시도 수의 정본은 `ActiveEvaluations.ATTEMPTS` 하나다.** 후보 선별과 관심도 조회가 같은 상수를 쓴다.

## 결과

- `digest` · `user` 가 같은 공개 조회를 읽어 규칙 사본이 없고, 사용자 모듈 사이의 되묻기가 없다.
- 부르는 쪽이 `event` 의 소속 기사 조회와 `tag` 조회를 잇는다. 조회를 엮는 일이고 규칙은 아니다.
- 값은 여전히 저장하지 않고 읽을 때 센다.

## 검토한 대안

| 대안 | 기각 이유 |
|---|---|
| `user` 가 사건 주제 공급 인터페이스를 선언하고 `digest` 가 답한다 | 사용자와 무관한 공유 값을 사용자 모듈이 다른 사용자 모듈에 되묻는다. 규칙의 주인이 그 값의 층(공유)과 어긋난 채 남는다 |
| 사건의 값은 `event` 의 공개 조회로, 활성 키 풀기는 `tag` 의 공개 조회로 옮긴다 | `event` 가 처음으로 태그 키 · 몫 규칙 · 활성 버전 맞추기를 지고, 함께 쓰는 활성 키 풀기와 몫 규칙이 두 모듈에 갈린다 |
