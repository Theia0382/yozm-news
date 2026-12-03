// 설정 화면의 주소와 탭 — 첫 화면 묶음(로그인 틀)이 키 관문 · 머리줄에 쓰므로 화면 부품을 들이지 않는다.

/** 설정의 다이제스트 탭 — 머리줄 "설정"이 여는 탭 */
export const SETTINGS_PATH = "/settings";

/** 설정의 LLM 키 탭 — 키가 없는 사용자를 보내는 곳 */
export const SETTINGS_KEYS_PATH = "/settings/keys";

/** 설정의 계정 탭 — 비밀번호 변경 · 복구 코드 */
export const SETTINGS_ACCOUNT_PATH = "/settings/account";

/** 설정 화면의 제목 */
export const SETTINGS_TITLE = "설정";

/** 설정의 탭 — 탭 줄의 차례대로 */
export const settingsTabs: readonly { path: string; name: string }[] = [
  { path: SETTINGS_PATH, name: "다이제스트" },
  { path: SETTINGS_KEYS_PATH, name: "LLM 키" },
  { path: SETTINGS_ACCOUNT_PATH, name: "계정" },
];
