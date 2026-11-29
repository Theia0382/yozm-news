// 홈 화면 문구 — 첫 화면 경로 · 이름, 카드의 링크 글자, 카드에 보일 흐름 수(docs/specs/web.md web-R32).
// 다른 기능 폴더도 첫 화면 경로 · 이름을 여기서 가져가므로 아무것도 가져오지 않는 문자열 상수만 둔다.

/** 홈 — 로그인 뒤 첫 화면 */
export const HOME_PATH = "/";

/** 홈 화면 이름 */
export const HOME_TITLE = "홈";

/** 오늘 다이제스트 카드에서 다이제스트 홈으로 가는 링크 */
export const DIGEST_HOME_LINK = "오늘 다이제스트 보기";

/** 변화 리포트 카드에서 리포트 목록으로 가는 링크 */
export const REPORTS_LINK = "변화 리포트 전체";

/** 사건 흐름 카드에서 사건 흐름 탭으로 가는 링크 */
export const STORYLINES_LINK = "사건 흐름 전체";

/** 변화 리포트 카드에서 그 종류의 리포트가 아직 없을 때 — 종류 이름은 리포트 문구(kindLabels)에서 받는다 */
export function noReportOfKind(kindLabel: string): string {
  return `${kindLabel} 리포트는 아직 없습니다.`;
}

/** 사건 흐름 카드에 보이는 흐름 수 — 마지막으로 정리한 순의 앞에서 센다(측정 전) */
export const HOME_STORYLINE_COUNT = 3;
