import type { components } from "@/shared/api/schema";

/** 스토리라인 상태 — 명세의 상태 열거 */
export type StorylineState =
  components["schemas"]["StorylineCardResponse"]["state"];

/** 스토리라인 상태의 화면 표기 — 정본. 마지막 기사 뒤 지난 시간으로 조회할 때 정해진다. 운영자 화면과 독자 화면이 함께 쓴다 */
export const storylineStateLabels = {
  ACTIVE: "진행",
  QUIET: "잠잠",
  ENDED: "끝남",
} as const satisfies Record<StorylineState, string>;

/**
 * 스토리라인 ID 의 화면 표기 — 정본. 스토리라인은 대표 기사로 부르지 않는다 — 독자 화면은 세션 사용자의 정리에서 고른 이름이 없을 때(정리되어야
 * 하지만 아직 정리되지 않은 흐름 · 꼭대기 글이 없는 꼭대기) 이것을 쓰고, 운영자 화면은 늘 이것을 쓴다. 운영자 화면과 독자 화면이 함께 쓴다
 */
export function storylineIdName(id: number): string {
  return `흐름 ${id}`;
}
