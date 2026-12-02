# ADR-0223: 다이제스트의 요약 길이는 사용자 설정이고 "다이제스트 분량" 구획에 있다

- 상태: 승인. 부분 대체 — 주요 뉴스 수를 정하는 것([ADR-0353](0353-an-item-whose-summaries-fall-short-of-the-top-story-summary-lower-bound-is-a-headline-the-next-item-takes-its-seat-and-the-count-is-recorded.md))
- 날짜: 2026-11-18
- 근거: [이슈 #177](https://github.com/Theia0382/yozm-news/issues/177) — 수용 기준의 결정 "원하는 분량을 사용자 설정으로 둘지 · 그 단계". 구현 커밋 `d3b074d`(설정 · V54) · `011bcbe`(지시의 길이 기준) · `3c4e6d0`(화면)
- 관련: [ADR-0209](0209-maximum-candidates-and-big-slots-are-user-settings-and-the-big-slot-takes-at-most-half.md)(보충 — 결과의 "다이제스트 분량" 구획에 요약 길이가 더해짐)

## 맥락

- 프롬프트의 사용자 프로필에 "원하는 분량"이 미설계로 남아 있었다. 최대 후보 수와 큰 슬롯 수는 이미 사용자 설정이다(ADR-0209) — 그것은 생성에 넘기는 입력의 양이고, 다이제스트 글의 길이가 아니다.
- 제품의 목적은 관심 뉴스를 짧은 시간 안에 파악하게 하는 것이고, 읽는 시간은 사람마다 다르다. 글이 길수록 출력 토큰(사용자 비용)도 는다.
- 출력 서술의 상한(개요 1,000 · 요약 2,000 코드 포인트)은 읽기의 처분이다 — 상한 안에서 얼마나 쓸지는 지시가 정한다.

## 결정

- **요약 길이는 사용자 설정이다 — 짧게 · 보통 · 자세히, 기본 보통.** 저장은 `user` 의 설정 행 칸이고, 다이제스트가 읽는 관심 설정 조회가 낸다.
- **단계의 뜻은 다이제스트의 지시가 정한다** — 단계마다 개요 · 주요 뉴스 요약의 길이 기준(코드 포인트 범위)이고, 정본은 `digest` 의 `PromptRules` 다. 값은 측정 전 목표다. `user` 는 고른 값만 저장한다.
- **화면의 자리는 "다이제스트 분량" 구획이다** — 후보 수 · 큰 슬롯 수와 함께 저장한다.
> 부분 대체 — [ADR-0353](0353-an-item-whose-summaries-fall-short-of-the-top-story-summary-lower-bound-is-a-headline-the-next-item-takes-its-seat-and-the-count-is-recorded.md). 지금 상태: [digest Spec](../specs/digest.md#항목-묶기와-가르기) digest-R145
- 주요 뉴스의 개수는 손잡이로 두지 않는다 — 그날 뉴스의 흐름 수가 정한다.

## 결과

- 사용자가 읽는 시간과 출력 비용을 고른다. 요약 길이가 외부 전송 고지의 항목이 된다(프롬프트의 지시에 길이 기준으로 들어간다).
- 길이 기준은 #182 의 실측으로 고친다.

## 검토한 대안

| 대안 | 기각 이유 |
|---|---|
| 설정 없이 지시가 고정 기준을 주고 글의 양은 후보 수를 따른다 | 후보 수는 입력 비용 · 구독 밖 노출을 고르는 값이라 읽는 시간을 대신하지 못한다 |
| 요약 길이와 주요 뉴스 수를 함께 단계로 | 분량 손잡이가 넷이 된다. 주요 뉴스 수는 그날의 흐름 수에 달려 사용자가 고르기 어렵다 |
| 요약 길이 · 추론 강도를 새 구획 "다이제스트 글"에 함께 | 분량(얼마나)과 글 길이가 떨어져 보이고 처리기 · 화면 구획이 하나 는다 |

## 후속 기록

- 2026-11-21: 결과 "출력 서술의 상한(개요 1,000 · 요약 2,000 코드 포인트)"의 개요 상한 — [digest Spec "출력 읽기"](../specs/digest.md#출력-읽기) digest-R5
- 2026-11-21: 결정 "단계의 뜻은 다이제스트의 지시가 정한다"의 실측 — 한 공급자 모델로 사용자 넷의 7일치 다이제스트를 만들어 재고 길이 기준을 정했다. 값은 개요 · 주요 뉴스 요약 순으로 짧게 250 ~ 400 · 100 ~ 300, 보통 500 ~ 800 · 200 ~ 500, 자세히 800 ~ 1,200 · 400 ~ 800 코드 포인트다([digest Spec "프롬프트 구성"](../specs/digest.md#프롬프트-구성) digest-R194)
- 2026-11-25: 결정 "요약 길이는 사용자 설정이다"의 기본 보통의 실측 — 한 공급자 모델로 사용자 넷의 7일치 다이제스트를 만들어 재고 기본 보통으로 정했다([이슈 #182](https://github.com/Theia0382/yozm-news/issues/182))
- 2026-11-27: 결정 "단계의 뜻은 다이제스트의 지시가 정한다" — 주요 뉴스 요약 길이 기준의 하한이 주요 뉴스가 되는 항목의 요약문 길이 기준이기도 하다([ADR-0353](0353-an-item-whose-summaries-fall-short-of-the-top-story-summary-lower-bound-is-a-headline-the-next-item-takes-its-seat-and-the-count-is-recorded.md) · [digest Spec "항목 묶기와 가르기"](../specs/digest.md#항목-묶기와-가르기) digest-R243)
- 2026-12-02: 결정 "화면의 자리는 '다이제스트 분량' 구획이다"의 그 구획이 설정의 다이제스트 탭에 있다 — [ADR-0369](0369-settings-is-split-into-digest-llm-key-and-account-tabs-holding-the-volume-and-model-sections-and-the-key-screen.md) · [web Spec "설정"](../specs/web.md#설정) web-R34
