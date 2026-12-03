import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen } from "@testing-library/react";
import { createMemoryRouter } from "react-router";
import { RouterProvider } from "react-router/dom";
import { describe, expect, it } from "vitest";
import { routes } from "@/app/routes";
import { AccountPage } from "@/features/account/AccountPage";
import { ArticleDetailPage } from "@/features/admin/ArticleDetailPage";
import { BigStorylinesPage } from "@/features/admin/BigStorylinesPage";
import { CollectionPage } from "@/features/admin/CollectionPage";
import { EvaluationDetailPage } from "@/features/admin/EvaluationDetailPage";
import { EvaluationListPage } from "@/features/admin/EvaluationListPage";
import { EvaluationPage } from "@/features/admin/EvaluationPage";
import { EventDetailPage } from "@/features/admin/EventDetailPage";
import { EventJudgementsPage } from "@/features/admin/EventJudgementsPage";
import { EventPublicationsPage } from "@/features/admin/EventPublicationsPage";
import { EventsPage } from "@/features/admin/EventsPage";
import { ProcessingPage } from "@/features/admin/ProcessingPage";
import { SamplePage } from "@/features/admin/SamplePage";
import { StorylineDetailPage } from "@/features/admin/StorylineDetailPage";
import { StorylinesPage } from "@/features/admin/StorylinesPage";
import { TagSetsPage } from "@/features/admin/TagSetsPage";
import { ThresholdsPage } from "@/features/admin/ThresholdsPage";
import { DigestDatesPage } from "@/features/digests/DigestDatesPage";
import { DigestDayPage } from "@/features/digests/DigestDayPage";
import { DigestHomePage } from "@/features/digests/DigestHomePage";
import { HomePage } from "@/features/home/HomePage";
import { InterestsPage } from "@/features/interests/InterestsPage";
import { VolumeModelPage } from "@/features/interests/VolumeModelPage";
import { KeysPage } from "@/features/keys/KeysPage";
import { ReportPage } from "@/features/reports/ReportPage";
import { ReportsPage } from "@/features/reports/ReportsPage";
import { StorylinePage as ReaderStorylinePage } from "@/features/storylines/StorylinePage";
import { StorylinesPage as ReaderStorylinesPage } from "@/features/storylines/StorylinesPage";
import { SubscriptionsPage } from "@/features/storylines/SubscriptionsPage";
import { UserStorylinePage } from "@/features/storylines/UserStorylinePage";
import { NoticesPage } from "@/features/notices/NoticesPage";
import { SettingsLayout } from "@/features/settings/SettingsLayout";
import { ApiClientContext, createApiClient } from "@/shared/api/client";
import type { components } from "@/shared/api/schema";
import {
  fakeServer,
  type Handler,
  json,
  TEST_BASE_URL,
} from "@/test/fakeServer";

/** 로그인 상태를 정한 가짜 서버로 경로를 그린다 */
function renderAt(
  path: string,
  me: components["schemas"]["MeResponse"],
  handlers: Record<string, Handler> = {},
) {
  const server = fakeServer({ "GET /api/me": () => json(me), ...handlers });
  const router = createMemoryRouter(routes, { initialEntries: [path] });
  render(
    <QueryClientProvider client={new QueryClient()}>
      <ApiClientContext.Provider
        value={createApiClient({ baseUrl: TEST_BASE_URL, fetch: server.fetch })}
      >
        <RouterProvider router={router} />
      </ApiClientContext.Provider>
    </QueryClientProvider>,
  );
  return router;
}

const SIGNED_IN: components["schemas"]["MeResponse"] = {
  result: "SIGNED_IN",
  userId: 1,
  email: "a@example.com",
  displayName: "앨리스",
  role: "USER",
  passwordChangeRequired: false,
  llmKeyRequired: false,
};

describe("routes", () => {
  it("로그인한 사용자에게 루트 경로에서 홈을 보여준다", async () => {
    renderAt("/", SIGNED_IN, {
      "GET /api/digests/latest": () => json({ day: null, status: null }),
      "GET /api/reports": () => json({ reports: [], next: null }),
      "GET /api/user-storylines": () => json({ userStorylines: [] }),
      "GET /api/topic-suggestions": () => json({ tagSetId: 1, topics: [] }),
      "GET /api/interests/tags": () =>
        json({
          tagSet: { id: 1, number: 1, topics: [], regions: [], formats: [] },
          preferences: {
            topics: ["politics"],
            excludedRegions: [],
            excludedFormats: [],
          },
        }),
    });

    expect(
      await screen.findByRole("heading", { level: 1, name: "홈" }),
    ).toBeInTheDocument();
    expect(
      await screen.findByText("아직 만든 다이제스트가 없습니다."),
    ).toBeInTheDocument();
  });

  it("로그인한 사용자에게 /today 에서 오늘 다이제스트를 보여준다", async () => {
    renderAt("/today", SIGNED_IN, {
      "GET /api/digests/latest": () => json({ day: null, status: null }),
    });

    expect(
      await screen.findByRole("heading", { level: 1, name: "오늘 다이제스트" }),
    ).toBeInTheDocument();
    expect(
      await screen.findByText("아직 만든 다이제스트가 없습니다."),
    ).toBeInTheDocument();
  });

  it.each([
    [undefined, HomePage],
    ["today", DigestHomePage],
    ["digests", DigestDatesPage],
    ["digests/:date", DigestDayPage],
  ])(
    "로그인 틀 아래 %s 경로가 홈 · 다이제스트 화면을 내려받는다",
    async (path, page) => {
      const signedIn = routes[0]?.children?.find(
        (route) => route.path === undefined,
      );
      const lazy = signedIn?.children?.find((route) =>
        path === undefined ? route.index === true : route.path === path,
      )?.lazy;

      expect(typeof lazy).toBe("function");
      const loaded = await (lazy as () => Promise<{ Component?: unknown }>)();
      expect(loaded.Component).toBe(page);
    },
  );

  it("로그인하지 않은 방문자는 루트 경로에서 로그인 화면으로 간다", async () => {
    const router = renderAt("/", {
      result: "ANONYMOUS",
      userId: null,
      email: null,
      displayName: null,
      role: null,
      passwordChangeRequired: false,
      llmKeyRequired: false,
    });

    expect(
      await screen.findByRole("heading", { level: 1, name: "로그인" }),
    ).toBeInTheDocument();
    expect(router.state.location.pathname).toBe("/login");
    expect(router.state.location.search).toBe("?next=%2F");
  });

  it("로그인 틀 아래 알림 경로가 알림 페이지를 내려받는다", async () => {
    const signedIn = routes[0]?.children?.find(
      (route) => route.path === undefined,
    );
    const notices = signedIn?.children?.find(
      (route) => route.path === "notices",
    );
    const lazy = notices?.lazy;

    expect(typeof lazy).toBe("function");
    const loaded = await (lazy as () => Promise<{ Component?: unknown }>)();
    expect(loaded.Component).toBe(NoticesPage);
  });

  it("로그인 틀 아래 관심 설정 경로가 관심 설정 화면을 내려받는다", async () => {
    const signedIn = routes[0]?.children?.find(
      (route) => route.path === undefined,
    );
    const lazy = signedIn?.children?.find(
      (route) => route.path === "interests",
    )?.lazy;

    expect(typeof lazy).toBe("function");
    const loaded = await (lazy as () => Promise<{ Component?: unknown }>)();
    expect(loaded.Component).toBe(InterestsPage);
  });

  it("로그인 틀 아래 설정 경로가 설정 틀을 내려받고, 최상위 keys 경로는 없다", async () => {
    const signedIn = routes[0]?.children?.find(
      (route) => route.path === undefined,
    );
    const lazy = signedIn?.children?.find(
      (route) => route.path === "settings",
    )?.lazy;

    expect(typeof lazy).toBe("function");
    const loaded = await (lazy as () => Promise<{ Component?: unknown }>)();
    expect(loaded.Component).toBe(SettingsLayout);
    expect(
      signedIn?.children?.find((route) => route.path === "keys"),
    ).toBeUndefined();
  });

  it.each([
    [undefined, VolumeModelPage],
    ["keys", KeysPage],
    ["account", AccountPage],
  ])("설정 틀 아래 %s 탭이 그 탭 내용을 내려받는다", async (path, page) => {
    const signedIn = routes[0]?.children?.find(
      (route) => route.path === undefined,
    );
    const settings = signedIn?.children?.find(
      (route) => route.path === "settings",
    );
    const lazy = settings?.children?.find((route) =>
      path === undefined ? route.index === true : route.path === path,
    )?.lazy;

    expect(typeof lazy).toBe("function");
    const loaded = await (lazy as () => Promise<{ Component?: unknown }>)();
    expect(loaded.Component).toBe(page);
  });

  it.each([
    ["storylines", ReaderStorylinesPage],
    ["storylines/subscriptions", SubscriptionsPage],
    ["storylines/:id", ReaderStorylinePage],
    ["user-storylines/:id", UserStorylinePage],
    ["reports", ReportsPage],
    ["reports/:id", ReportPage],
  ])("로그인 틀 아래 %s 경로가 독자 화면을 내려받는다", async (path, page) => {
    const signedIn = routes[0]?.children?.find(
      (route) => route.path === undefined,
    );
    const lazy = signedIn?.children?.find((route) => route.path === path)?.lazy;

    expect(typeof lazy).toBe("function");
    const loaded = await (lazy as () => Promise<{ Component?: unknown }>)();
    expect(loaded.Component).toBe(page);
  });

  it("운영자 화면 아래 수집 현황 경로가 수집 현황 화면을 내려받는다", async () => {
    const admin = routes[0]?.children?.find((route) => route.path === "admin");
    const collection = admin?.children?.find(
      (route) => route.path === "collection",
    );
    const lazy = collection?.lazy;

    expect(typeof lazy).toBe("function");
    const loaded = await (lazy as () => Promise<{ Component?: unknown }>)();
    expect(loaded.Component).toBe(CollectionPage);
  });

  it("운영자 화면 아래 평가 현황 경로가 평가 현황 화면을 내려받는다", async () => {
    const admin = routes[0]?.children?.find((route) => route.path === "admin");
    const evaluation = admin?.children?.find(
      (route) => route.path === "evaluation",
    );
    const lazy = evaluation?.lazy;

    expect(typeof lazy).toBe("function");
    const loaded = await (lazy as () => Promise<{ Component?: unknown }>)();
    expect(loaded.Component).toBe(EvaluationPage);
  });

  it("운영자 화면 아래 처리 현황 경로가 처리 현황 화면을 내려받는다", async () => {
    const admin = routes[0]?.children?.find((route) => route.path === "admin");
    const processing = admin?.children?.find(
      (route) => route.path === "processing",
    );
    const lazy = processing?.lazy;

    expect(typeof lazy).toBe("function");
    const loaded = await (lazy as () => Promise<{ Component?: unknown }>)();
    expect(loaded.Component).toBe(ProcessingPage);
  });

  it.each([
    ["evaluations", "EvaluationListPage", () => EvaluationListPage],
    ["evaluations/:id", "EvaluationDetailPage", () => EvaluationDetailPage],
    ["samples", "SamplePage", () => SamplePage],
    ["tag-sets", "TagSetsPage", () => TagSetsPage],
    ["thresholds", "ThresholdsPage", () => ThresholdsPage],
    ["events", "EventsPage", () => EventsPage],
    ["events/:id", "EventDetailPage", () => EventDetailPage],
    ["articles/:id", "ArticleDetailPage", () => ArticleDetailPage],
    ["storylines", "StorylinesPage", () => StorylinesPage],
    ["storylines/:id", "StorylineDetailPage", () => StorylineDetailPage],
    ["big-storylines", "BigStorylinesPage", () => BigStorylinesPage],
    ["event-judgements", "EventJudgementsPage", () => EventJudgementsPage],
  ])(
    "운영자 화면 아래 %s 경로가 %s 를 내려받는다",
    async (path, _name, component) => {
      const admin = routes[0]?.children?.find(
        (route) => route.path === "admin",
      );
      const lazy = admin?.children?.find((route) => route.path === path)?.lazy;

      expect(typeof lazy).toBe("function");
      const loaded = await (lazy as () => Promise<{ Component?: unknown }>)();
      expect(loaded.Component).toBe(component());
    },
  );

  it("운영자 화면 아래 이벤트 발행 경로가 이벤트 발행 화면을 내려받는다", async () => {
    const admin = routes[0]?.children?.find((route) => route.path === "admin");
    const publications = admin?.children?.find(
      (route) => route.path === "event-publications",
    );
    const lazy = publications?.lazy;

    expect(typeof lazy).toBe("function");
    const loaded = await (lazy as () => Promise<{ Component?: unknown }>)();
    expect(loaded.Component).toBe(EventPublicationsPage);
  });
});
