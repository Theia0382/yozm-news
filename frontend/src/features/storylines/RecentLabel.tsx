import { summaryHeadings } from "@/features/storylines/storylineTexts";

/**
 * 최근 전개 글 앞의 이름표 — 본문과 같은 줄에 흐린 글씨로 두어 글과 갈라 보이게 한다. 홈의 사건 흐름 카드 · 사건 흐름 탭의 카드 · 개인 흐름
 * 화면의 갈래가 함께 쓴다(docs/specs/web.md web-R12 · web-R32)
 */
export function RecentLabel() {
  return (
    <span className="text-muted-foreground">{summaryHeadings.recent}</span>
  );
}
