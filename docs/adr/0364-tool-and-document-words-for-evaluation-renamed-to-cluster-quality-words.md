# ADR-0364: 도구 · 운영 안내 · 현행 문서의 "평가"를 군집 품질 쪽 말로 바꾼다

- 상태: 승인
- 날짜: 2026-11-30
- 근거: [이슈 #302](https://github.com/Theia0382/yozm-news/issues/302) — 도구 디렉터리와 운영 안내 · 현행 문서의 이름을 바꿈(`cc07c15` · `7a37060`)
- 관련: [ADR-0331](0331-a-development-term-has-only-the-meaning-of-one-code-name-and-words-with-several-meanings-are-renamed-per-meaning.md)(이름 표에 "평가" 행을 더한다 — 보충), [ADR-0096](0096-instance-bound-evaluation-data-kept-out-of-the-public-repository-and-defaults-cite-only-the-evaluation-set.md)(결정 셋째 항목의 문구 "평가 세트로 정했다" — 부분 대체), [ADR-0320](0320-operator-screens-operations-docs-and-the-evaluation-tool-also-call-a-storyline-an-event-flow-and-a-big-one-a-big-topic.md)(도구 출력의 흐름 · 큰 화제 — 그대로), [ADR-0362](0362-cluster-quality-tool-is-one-java-program-reading-json-sample-directories-with-a-port-of-cpython-random.md)(군집 품질 도구)

## 맥락

- "평가"는 `evaluation` 모듈의 평가(Jev 판정)와 태그의 "공유 평가"가 쓰는 말이다. 사건 묶기 · 스토리라인 잇기를 정답 라벨과 견주는 도구와 그 문서도 "평가 도구" · "평가 세트" · "사건 묶기 평가하기"처럼 같은 말을 썼다(ADR-0331 의 "한 말에 한 뜻"에 걸린다).
- 도구가 재는 것은 사건(기사의 군집)과 스토리라인(사건의 겹치는 군집)의 품질이다. "군집"은 ADR-0331 의 이름 표가 B-cubed 의 군집으로 정한 말이다.

## 결정

- **도구 · 운영 안내 · 현행 문서의 이름을 아래로 바꾼다.**

  | 지금까지 | 바꾼 뒤 |
  |---|---|
  | 평가 도구 · 사건 평가 도구 | 군집 품질 도구(`tools/cluster-quality`) |
  | 사건 묶기 평가하기 | 사건 묶기 품질 재기(`docs/operations/event-clustering-quality.md`) |
  | 흐름 평가하기 · 스토리라인 평가 | 흐름 품질 재기 · 스토리라인 품질 재기(`docs/operations/storyline-quality.md`) |
  | 평가 세트 | 라벨 세트 |
  | 평가 디렉터리 | 표본 디렉터리 |
  | 평가 인스턴스 | 덤프 인스턴스 |
  | 평가 지표 | 품질 지표 |
  | 테스트 전략 ⑪ 품질 평가(라벨 평가 세트) | 품질 측정(라벨 세트) |

- **바꾸지 않는 것** — `evaluation` 모듈 · 태그의 "공유 평가" · "평가기" 등 Jev 판정의 평가, ADR 본문, 동결 자료 · 조사 자료의 본문, ADR 제목을 옮긴 색인 행이다. 공개 문서가 기본값의 근거로 적는 문구는 "라벨 세트로 정했다"다.

## 결과

- 운영 안내의 파일 이름이 바뀌어, 그 문서를 가리키는 ADR 의 링크는 형식 정정으로 고쳤다. ADR 본문의 옛 낱말은 그때의 기록으로 남는다.
- 라벨 기준 절 제목 "라벨 기준 N판"은 도구 시험이 읽는 표지라 그대로다.

## 검토한 대안

| 대안 | 기각 이유 |
|---|---|
| 디렉터리 이름만 바꾼다 | 경로는 군집 품질인데 문서는 "평가 도구"라 불러 이름이 하나 더 는다 |
| `eval` 이 든 이름을 쓴다 | `evaluation` 모듈의 평가와 겹친다 |
| 재는 값(정확도)이나 방법(라벨 대조)으로 이름 짓는다 | 정확도는 관계 · 큰 화제 재현율까지 담기에 좁고, 라벨 대조는 무엇을 대조하는지가 이름에 없다 |
