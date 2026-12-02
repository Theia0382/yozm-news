import { NavLink, Outlet } from "react-router";
import {
  SETTINGS_TITLE,
  settingsTabs,
} from "@/features/settings/settingsTexts";
import { NARROW_WIDTH, PAGE_FRAME } from "@/shared/ui/widths";

/**
 * 설정 화면의 틀 — 제목과 탭 줄(다이제스트 · LLM 키 · 계정)을 두고 지금 탭의 내용을 그린다. 지금 탭은 주소가 정확히 같은 탭 하나다.
 * 세 탭 모두 LLM 키가 없어도 간다(docs/specs/web.md "설정").
 */
export function SettingsLayout() {
  return (
    <section className={`${PAGE_FRAME} ${NARROW_WIDTH} space-y-8`}>
      <div className="space-y-3">
        <h1 className="text-2xl font-bold">{SETTINGS_TITLE}</h1>
        <nav aria-label={SETTINGS_TITLE} className="flex gap-x-4 border-b pb-2">
          {settingsTabs.map((tab) => (
            <NavLink key={tab.path} to={tab.path} end className={tabClass}>
              {tab.name}
            </NavLink>
          ))}
        </nav>
      </div>
      <Outlet />
    </section>
  );
}

function tabClass({ isActive }: { isActive: boolean }): string {
  return isActive ? "font-semibold underline" : "text-muted-foreground";
}
