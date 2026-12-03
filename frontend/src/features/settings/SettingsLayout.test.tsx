import { screen, within } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { SettingsLayout } from "@/features/settings/SettingsLayout";
import { renderRoutes } from "@/test/renderRoutes";

/** 설정 틀 아래 세 탭 자리에 탭마다 다른 내용을 꽂는다 — 틀이 지금 탭의 내용을 그리는지 본다 */
function renderSettings(entry: string) {
  return renderRoutes(
    [
      {
        path: "/settings",
        element: <SettingsLayout />,
        children: [
          { index: true, element: <p>다이제스트 탭 내용</p> },
          { path: "keys", element: <p>LLM 키 탭 내용</p> },
          { path: "account", element: <p>계정 탭 내용</p> },
        ],
      },
    ],
    entry,
    {},
  );
}

function tabs() {
  return within(screen.getByRole("navigation", { name: "설정" })).getAllByRole(
    "link",
  );
}

describe("SettingsLayout", () => {
  it.each([
    ["/settings", "다이제스트 탭 내용", "다이제스트"],
    ["/settings/keys", "LLM 키 탭 내용", "LLM 키"],
    ["/settings/account", "계정 탭 내용", "계정"],
  ])(
    "%s 에서 제목 · 탭 줄과 그 탭의 내용을 그리고, 그 탭 하나만 지금 탭이다",
    async (entry, content, current) => {
      renderSettings(entry);

      expect(await screen.findByText(content)).toBeInTheDocument();
      expect(
        screen.getByRole("heading", { level: 1, name: "설정" }),
      ).toBeInTheDocument();
      expect(tabs().map((tab) => tab.textContent)).toEqual([
        "다이제스트",
        "LLM 키",
        "계정",
      ]);
      expect(tabs().map((tab) => tab.getAttribute("href"))).toEqual([
        "/settings",
        "/settings/keys",
        "/settings/account",
      ]);
      expect(
        tabs()
          .filter((tab) => tab.getAttribute("aria-current") === "page")
          .map((tab) => tab.textContent),
      ).toEqual([current]);
    },
  );
});
