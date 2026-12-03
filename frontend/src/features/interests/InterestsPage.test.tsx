import { screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it } from "vitest";
import {
  type InterestSettings,
  type InterestSources,
  type InterestTags,
} from "@/features/interests/interestQueries";
import { InterestsPage } from "@/features/interests/InterestsPage";
import { RequireSignIn } from "@/features/session/RequireSignIn";
import { json, problem, type Handler } from "@/test/fakeServer";
import { bodiesOf, renderRoutes, SIGNED_IN_ME } from "@/test/renderRoutes";

/** 체계 버전 1 — 분야 둘, 지역 하나, 형식 둘(하나는 기본 제외) */
const TAG_SET: InterestTags["tagSet"] = {
  id: 1,
  number: 1,
  topics: [
    {
      key: "politics",
      name: "정치",
      subtopics: [{ key: "politics.executive", name: "행정" }],
    },
    {
      key: "economy",
      name: "경제",
      subtopics: [
        { key: "economy.markets", name: "시장" },
        { key: "economy.industry", name: "산업" },
      ],
    },
  ],
  regions: [{ key: "china", name: "중국" }],
  formats: [
    { key: "brief", name: "단신·공지", excludedByDefault: true },
    { key: "analysis", name: "분석", excludedByDefault: false },
  ],
};

/** 새 계정 — 구독 없음, 기본 제외 형식만 */
const NEW_ACCOUNT: InterestTags = {
  tagSet: TAG_SET,
  preferences: { topics: [], excludedRegions: [], excludedFormats: ["brief"] },
};

const SOURCES: InterestSources = {
  sources: [
    { id: 3, name: null },
    { id: 5, name: "알림일보" },
  ],
  excluded: [],
};

const SETTINGS: InterestSettings = {
  timezone: "Asia/Seoul",
  digestTime: "07:00",
  weeklyReport: true,
  weeklyReportDay: "MONDAY",
  monthlyReport: true,
  monthlyReportDay: 1,
  monthlyReportDayRange: { min: 1, max: 31 },
};

function renderInterests(
  handlers: Record<string, Handler>,
  entry = "/interests",
) {
  return renderRoutes(
    [{ path: "/interests", element: <InterestsPage /> }],
    entry,
    {
      "GET /api/interests/tags": () => json(NEW_ACCOUNT),
      "GET /api/interests/sources": () => json(SOURCES),
      "GET /api/interests/settings": () => json(SETTINGS),
      "GET /api/reports/conditions": () =>
        json({ minDigestDays: 3, minWeeklyReports: 2 }),
      ...handlers,
    },
  );
}

async function section(name: string) {
  return within(await screen.findByRole("region", { name }));
}

/** 로그인 틀 안에 그린다 — 401 이면 틀이 읽는 로그인 상태를 다시 읽는지 본다 */
function renderGuardedInterests(handlers: Record<string, Handler>) {
  return renderRoutes(
    [
      {
        element: <RequireSignIn />,
        children: [{ path: "/interests", element: <InterestsPage /> }],
      },
    ],
    "/interests",
    {
      "GET /api/me": () => json(SIGNED_IN_ME),
      "GET /api/notices/unread-count": () => json({ count: 0 }),
      "GET /api/interests/tags": () => json(NEW_ACCOUNT),
      "GET /api/interests/sources": () => json(SOURCES),
      "GET /api/interests/settings": () => json(SETTINGS),
      "GET /api/reports/conditions": () =>
        json({ minDigestDays: 3, minWeeklyReports: 2 }),
      ...handlers,
    },
  );
}

function meRequests(server: { requests: { path: string }[] }): number {
  return server.requests.filter((r) => r.path === "/api/me").length;
}

describe("InterestsPage", () => {
  it("다이제스트 분량 · 모델 절은 없다 — 설정의 다이제스트 탭에 있다", async () => {
    renderInterests({});

    await section("구독할 주제");
    await section("일정 · 변화 리포트");
    expect(
      screen.getAllByRole("heading", { level: 2 }).map((h) => h.textContent),
    ).toEqual([
      "구독할 주제",
      "뺄 지역",
      "뺄 형식",
      "뺄 소스",
      "일정 · 변화 리포트",
    ]);
    expect(
      screen.queryByRole("region", { name: "다이제스트 분량" }),
    ).not.toBeInTheDocument();
    expect(
      screen.queryByRole("region", { name: "모델" }),
    ).not.toBeInTheDocument();
  });

  it("고지 페이지로 가는 링크를 둔다", async () => {
    renderInterests({});

    expect(
      await screen.findByRole("link", {
        name: "저장하는 것과 LLM 공급자에게 보내는 것",
      }),
    ).toHaveAttribute("href", "/privacy");
  });

  it("태그 조회가 401 이면 로그인 상태를 다시 읽고 읽기 실패를 알리지 않는다", async () => {
    const { server } = renderGuardedInterests({
      "GET /api/interests/tags": () => problem(401, "로그인이 필요합니다"),
    });

    await waitFor(() => expect(meRequests(server)).toBe(2));
    expect(
      screen.queryByText("관심 설정을 읽지 못했습니다."),
    ).not.toBeInTheDocument();
  });

  it("조회가 모두 200 이면 로그인 상태를 다시 읽지 않는다", async () => {
    const { server } = renderGuardedInterests({});

    await section("일정 · 변화 리포트");
    await new Promise((resolve) => setTimeout(resolve, 50));
    expect(meRequests(server)).toBe(1);
  });

  it("리포트 설명은 서버가 낸 생성 조건의 수로 만들지 않는 경우를 안내한다", async () => {
    renderInterests({});
    const schedule = await section("일정 · 변화 리포트");

    expect(
      await schedule.findByText(
        /그 주에 다이제스트를 받은 날이 3일보다 적으면 주간 리포트를, 그 기간 안의 주간 리포트가 2편보다 적으면 월간 리포트를 만들지 않습니다\./,
      ),
    ).toBeInTheDocument();
  });

  it("생성 조건을 읽지 못하면 수 없이 안내한다", async () => {
    renderInterests({
      "GET /api/reports/conditions": () => problem(500, "읽지 못함"),
    });
    const schedule = await section("일정 · 변화 리포트");

    expect(
      await schedule.findByText(
        /그 기간에 받은 다이제스트\(주간\)나 주간 리포트\(월간\)가 적으면 만들지 않습니다\./,
      ),
    ).toBeInTheDocument();
  });

  it("새 계정은 구독이 없다고 안내하고 기본 제외 형식만 켜져 있다", async () => {
    renderInterests({});

    const topics = await section("구독할 주제");
    expect(topics.getByRole("note")).toHaveTextContent(
      "구독한 주제가 없어 다이제스트에 구독 기사가 들어가지 않습니다. 관심 있는 주제를 고르세요.",
    );
    expect(topics.getByRole("checkbox", { name: "정치" })).not.toBeChecked();
    const formats = await section("뺄 형식");
    expect(formats.getByRole("checkbox", { name: "단신·공지" })).toBeChecked();
    expect(formats.getByRole("checkbox", { name: "분석" })).not.toBeChecked();
  });

  it("분야를 켜면 그 아래 주제가 켜진 채 잠기고, 저장하면 고른 키를 보내고 알린다", async () => {
    let saved = NEW_ACCOUNT;
    const { server } = renderInterests({
      "GET /api/interests/tags": () => json(saved),
      "PUT /api/interests/tags": () => {
        saved = {
          tagSet: TAG_SET,
          preferences: {
            topics: ["economy", "politics.executive"],
            excludedRegions: ["china"],
            excludedFormats: ["brief"],
          },
        };
        return json({
          result: "SAVED",
          preferences: saved.preferences,
          activeTagSetId: null,
        });
      },
    });
    const user = userEvent.setup();
    const topics = await section("구독할 주제");

    await user.click(topics.getByRole("checkbox", { name: "경제" }));
    expect(topics.getByRole("checkbox", { name: "시장" })).toBeChecked();
    expect(topics.getByRole("checkbox", { name: "산업" })).toHaveAttribute(
      "aria-disabled",
      "true",
    );
    await user.click(topics.getByRole("checkbox", { name: "행정" }));
    await user.click(
      (await section("뺄 지역")).getByRole("checkbox", { name: "중국" }),
    );
    await user.click(
      screen.getByRole("button", { name: "주제 · 지역 · 형식 저장" }),
    );

    expect(await screen.findByRole("status")).toHaveTextContent(
      "주제 · 지역 · 형식을 저장했습니다.",
    );
    expect(bodiesOf(server, "PUT", "/api/interests/tags")).toEqual([
      {
        tagSetId: 1,
        topics: ["economy", "politics.executive"],
        excludedRegions: ["china"],
        excludedFormats: ["brief"],
      },
    ]);
    // 다시 읽은 서버 값으로 채워지고, 구독이 생겨 안내가 사라진다
    expect(
      (await section("구독할 주제")).queryByRole("note"),
    ).not.toBeInTheDocument();
    expect(
      (await section("구독할 주제")).getByRole("checkbox", { name: "경제" }),
    ).toBeChecked();
  });

  it("그사이 태그 체계가 바뀌었으면 다시 읽고 다시 저장하라고 알린다", async () => {
    let reads = 0;
    renderInterests({
      "GET /api/interests/tags": () => {
        reads += 1;
        return json(
          reads === 1
            ? NEW_ACCOUNT
            : { ...NEW_ACCOUNT, tagSet: { ...TAG_SET, id: 2, number: 2 } },
        );
      },
      "PUT /api/interests/tags": () =>
        json({
          result: "TAG_SET_CHANGED",
          preferences: null,
          activeTagSetId: 2,
        }),
    });
    const user = userEvent.setup();
    await section("구독할 주제");

    await user.click(
      screen.getByRole("button", { name: "주제 · 지역 · 형식 저장" }),
    );

    expect(await screen.findByRole("alert")).toHaveTextContent(
      "그사이 태그 체계가 바뀌었습니다. 새 체계로 다시 읽었으니 확인하고 다시 저장해 주세요.",
    );
    expect(reads).toBe(2);
  });

  it("소스 이름을 보이고 고른 소스를 빼도록 저장한다", async () => {
    const { server } = renderInterests({
      "PUT /api/interests/sources": () =>
        json({ result: "SAVED", excluded: [5] }),
    });
    const user = userEvent.setup();
    const sources = await section("뺄 소스");

    expect(
      await sources.findByRole("checkbox", { name: "이름 없는 소스 #3" }),
    ).toBeInTheDocument();
    await user.click(sources.getByRole("checkbox", { name: "알림일보" }));
    await user.click(sources.getByRole("button", { name: "뺄 소스 저장" }));

    expect(await sources.findByRole("status")).toHaveTextContent(
      "뺄 소스를 저장했습니다.",
    );
    expect(bodiesOf(server, "PUT", "/api/interests/sources")).toEqual([
      { excluded: [5] },
    ]);
  });

  it("리포트 절에서 받은 변화 리포트 목록으로 잇는다", async () => {
    renderInterests({});
    const schedule = await section("일정 · 변화 리포트");

    expect(
      schedule.getByRole("link", { name: "받은 변화 리포트 보기" }),
    ).toHaveAttribute("href", "/reports");
  });

  it("일정 · 리포트를 저장한다", async () => {
    const { server } = renderInterests({
      "PUT /api/interests/settings": () =>
        json({ result: "SAVED", settings: SETTINGS }),
    });
    const user = userEvent.setup();
    const schedule = await section("일정 · 변화 리포트");

    expect(await schedule.findByLabelText("시간대")).toHaveValue("Asia/Seoul");
    expect(schedule.getByLabelText("다이제스트를 만드는 시각")).toHaveValue(
      "07:00",
    );
    expect(
      schedule.queryByLabelText("자유 텍스트 관심사"),
    ).not.toBeInTheDocument();
    await user.selectOptions(
      schedule.getByLabelText("주간 리포트 요일"),
      "금요일",
    );
    expect(schedule.getByLabelText("월간 리포트 날짜")).toHaveValue("1");
    expect(
      within(schedule.getByLabelText("월간 리포트 날짜")).getAllByRole(
        "option",
      ),
    ).toHaveLength(31);
    await user.selectOptions(
      schedule.getByLabelText("월간 리포트 날짜"),
      "31일",
    );
    await user.click(
      schedule.getByRole("checkbox", { name: "월간 변화 리포트 받기" }),
    );
    expect(schedule.getByLabelText("월간 리포트 날짜")).toBeDisabled();
    await user.click(
      schedule.getByRole("button", { name: "일정 · 리포트 저장" }),
    );

    expect(await schedule.findByRole("status")).toHaveTextContent(
      "일정 · 리포트를 저장했습니다.",
    );
    expect(bodiesOf(server, "PUT", "/api/interests/settings")).toEqual([
      {
        timezone: "Asia/Seoul",
        digestTime: "07:00",
        weeklyReport: true,
        weeklyReportDay: "FRIDAY",
        monthlyReport: false,
        monthlyReportDay: 31,
      },
    ]);
  });

  it("주간 리포트를 끄면 월간 리포트 칸을 막고 까닭을 알린다", async () => {
    renderInterests({});
    const user = userEvent.setup();
    const schedule = await section("일정 · 변화 리포트");
    const monthly = await schedule.findByRole("checkbox", {
      name: "월간 변화 리포트 받기",
    });

    // 대조 — 주간을 켜 두면 월간 칸을 고를 수 있고 안내가 없다
    expect(monthly).not.toHaveAttribute("aria-disabled", "true");
    expect(schedule.getByLabelText("월간 리포트 날짜")).toBeEnabled();
    expect(
      schedule.queryByText(
        "월간 리포트는 그 기간의 주간 리포트를 모아 만들어, 주간 리포트를 받을 때만 만듭니다.",
      ),
    ).not.toBeInTheDocument();

    await user.click(
      schedule.getByRole("checkbox", { name: "주간 변화 리포트 받기" }),
    );

    expect(monthly).toHaveAttribute("aria-disabled", "true");
    expect(schedule.getByLabelText("월간 리포트 날짜")).toBeDisabled();
    expect(
      schedule.getByText(
        "월간 리포트는 그 기간의 주간 리포트를 모아 만들어, 주간 리포트를 받을 때만 만듭니다.",
      ),
    ).toBeInTheDocument();
  });

  it.each([
    [
      "UNKNOWN_TIMEZONE",
      { result: "UNKNOWN_TIMEZONE", settings: null },
      "모르는 시간대입니다. Asia/Seoul 같은 시간대 이름을 적어 주세요.",
    ],
  ] as const)(
    "설정 저장이 %s 이면 저장하지 않은 까닭을 알린다",
    async (_result, response, text) => {
      renderInterests({ "PUT /api/interests/settings": () => json(response) });
      const user = userEvent.setup();
      const schedule = await section("일정 · 변화 리포트");

      await user.click(
        await schedule.findByRole("button", {
          name: "일정 · 리포트 저장",
        }),
      );

      expect(await schedule.findByRole("alert")).toHaveTextContent(text);
    },
  );
});
