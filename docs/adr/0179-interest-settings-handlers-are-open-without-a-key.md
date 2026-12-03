# ADR-0179: 관심 설정 처리기는 키 없이 연다

- 상태: 승인. 부분 대체 — 계정 설정과 섞지 않는 것([ADR-0369](0369-settings-is-split-into-digest-llm-key-and-account-tabs-holding-the-volume-and-model-sections-and-the-key-screen.md))
- 날짜: 2026-11-15
- 근거: [이슈 #151](https://github.com/Theia0382/yozm-news/issues/151)
- 관련: [ADR-0160](0160-users-without-a-key-may-use-key-account-and-notice-handlers.md)(부분 대체 — 결정 두 항목의 열거를 넓힌다. 결과 절의 기준 "그 처리기가 내용을 내는지"를 적용한 것이다), [ADR-0003](0003-byok-personalized-digest.md)(보충 — "키 등록 페이지만"의 범위), [ADR-0158](0158-requests-of-session-users-without-a-key-are-closed-by-default-and-handlers-open-without-a-key-carry-a-platform-annotation.md)(키 관문)

## 맥락

- 키 없는 사용자에게는 표시한 처리기만 연다. 지금 연 것은 키 · 계정 · 알림 처리기이고, 새 처리기를 키 없이 열지는 그 처리기가 내용(다이제스트 · 헤드라인)을 내는지로 가른다.
- 관심 설정(태그 선호 · 제외 소스 · 일정 · 관심사 · 리포트 · 모델)의 처리기는 사용자의 설정을 읽고 쓸 뿐 내용을 내지 않는다.

## 결정

- **관심 설정 처리기를 키 없이 연다.**
> 부분 대체(둘째 문장) — [ADR-0369](0369-settings-is-split-into-digest-llm-key-and-account-tabs-holding-the-volume-and-model-sections-and-the-key-screen.md). 지금 상태: [web Spec "설정"](../specs/web.md#설정) web-R34
- **화면은 관심 설정(`/interests`)에도 가게 둔다.** 계정 설정(`/settings`)과 섞지 않는다. 키가 없으면 공급자 · 모델 절은 키 등록을 안내한다.

## 결과

- 키를 등록하기 전에도 관심을 정할 수 있다.
- 서비스의 내용을 내는 처리기는 그대로 닫힌다.

## 검토한 대안

| 대안 | 기각 이유 |
|---|---|
| 관심 설정 처리기를 키 관문 뒤에 둔다 | 내용을 내지 않는 처리기를 닫아 ADR-0160 의 기준과 어긋난다 |
| 계정 설정 화면에 관심 설정을 더한다 | 계정 설정과 서비스 설정이 한 화면에 섞인다 |
