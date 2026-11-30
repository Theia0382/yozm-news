import { screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { describe, expect, it } from "vitest";
import { UserStorylinePage } from "@/features/storylines/UserStorylinePage";
import {
  subscriptionHandlers,
  trackingStates,
  userDetail,
} from "@/features/storylines/storylineTestKit";
import { json, problem } from "@/test/fakeServer";
import { renderRoutes } from "@/test/renderRoutes";

const ROUTES = [
  { path: "/user-storylines/:id", element: <UserStorylinePage /> },
  { path: "/storylines", element: <p>사건 흐름 탭</p> },
];

const NO_ITEMS = () => json({ items: [], next: null });
const UNTRACKED = (request: Request) => trackingStates(request, () => false);

describe("UserStorylinePage", () => {
  it("흐름 전체의 정리와 정리 시각을 보이고, 갈래가 하나면 타임라인 링크만 둔다", async () => {
    renderRoutes(ROUTES, "/user-storylines/3", {
      "GET /api/user-storylines/3": () => json(userDetail(3)),
      "GET /api/user-storylines/3/items": NO_ITEMS,
      "GET /api/storyline-subscriptions/states": UNTRACKED,
    });

    expect(
      await screen.findByRole("heading", { level: 1, name: "의대 정원 갈등" }),
    ).toBeInTheDocument();
    expect(
      screen.getByRole("heading", { level: 2, name: "흐름 요약" }),
    ).toBeInTheDocument();
    expect(
      screen.getByText("정부와 의료계가 정원을 두고 맞서 왔다."),
    ).toBeInTheDocument();
    expect(
      screen.getByRole("heading", { level: 2, name: "최근 전개" }),
    ).toBeInTheDocument();
    expect(screen.getByText("협의체가 다시 열렸다.")).toBeInTheDocument();
    expect(
      screen.getByRole("link", { name: "사건 타임라인 보기" }),
    ).toHaveAttribute("href", "/storylines/103");
    expect(screen.queryByRole("list", { name: "이 흐름의 갈래" })).toBeNull();
    // 갈래 하나에 흐름 밖 갈래도 없으면 그림을 그리지 않는다
    expect(screen.queryByRole("figure", { name: "흐름 그림" })).toBeNull();
    expect(
      screen.getByRole("link", { name: "사건 흐름 목록" }),
    ).toHaveAttribute("href", "/storylines");
  });

  it("갈래가 둘 이상이면 갈래마다 정리와 타임라인 링크를 보이고, 글이 없는 갈래는 링크만 둔다", async () => {
    renderRoutes(ROUTES, "/user-storylines/3", {
      "GET /api/user-storylines/3": () =>
        json(
          userDetail(3, {
            tops: [
              {
                storylineId: 103,
                state: "ACTIVE",
                title: "정원 확대 발표",
                summary: "정부가 확대 규모를 내놓았다.",
                recent: "대학별 배정이 나왔다.",
                descendants: 0,
                next: [],
              },
              {
                storylineId: 207,
                state: "QUIET",
                title: null,
                summary: null,
                recent: null,
                descendants: 0,
                next: [],
              },
            ],
          }),
        ),
      "GET /api/user-storylines/3/items": NO_ITEMS,
      "GET /api/storyline-subscriptions/states": UNTRACKED,
    });

    const parts = await screen.findByRole("list", { name: "이 흐름의 갈래" });
    const [written, unwritten] = within(parts).getAllByRole("listitem");
    expect(
      within(written!).getByRole("heading", { name: "정원 확대 발표" }),
    ).toBeInTheDocument();
    expect(written).toHaveTextContent("정부가 확대 규모를 내놓았다.");
    expect(written).toHaveTextContent("최근 전개 대학별 배정이 나왔다.");
    expect(within(written!).getByText("최근 전개")).toHaveClass(
      "text-muted-foreground",
    );
    expect(
      within(written!).getByRole("link", { name: "사건 타임라인 보기" }),
    ).toHaveAttribute("href", "/storylines/103");
    expect(
      within(unwritten!).getByRole("heading", {
        name: "아직 정리되지 않은 갈래",
      }),
    ).toBeInTheDocument();
    expect(unwritten).not.toHaveTextContent("최근 전개");
    expect(unwritten).toHaveTextContent(/^아직 정리되지 않은 갈래잠잠 · /);
    expect(
      within(unwritten!).getByRole("link", { name: "사건 타임라인 보기" }),
    ).toHaveAttribute("href", "/storylines/207");
  });

  it("갈래와 그 사이 이어짐 · 하위 수 · 갈라진 다른 갈래를 그림으로 보이고 상자는 타임라인 · 다른 흐름 화면으로 간다", async () => {
    renderRoutes(ROUTES, "/user-storylines/3", {
      "GET /api/user-storylines/3": () =>
        json(
          userDetail(3, {
            tops: [
              {
                storylineId: 101,
                state: "QUIET",
                title: "법안 발의",
                summary: null,
                recent: null,
                descendants: 0,
                next: [
                  { storylineId: 102, inFlow: true, userStorylines: [] },
                  {
                    storylineId: 301,
                    inFlow: false,
                    userStorylines: [{ id: 8, title: "헌법 소원 공방" }],
                  },
                  { storylineId: 302, inFlow: false, userStorylines: [] },
                ],
              },
              {
                storylineId: 102,
                state: "ACTIVE",
                title: null,
                summary: null,
                recent: null,
                descendants: 2,
                next: [],
              },
            ],
          }),
        ),
      "GET /api/user-storylines/3/items": NO_ITEMS,
      "GET /api/storyline-subscriptions/states": UNTRACKED,
    });

    const figure = await screen.findByRole("figure", { name: "흐름 그림" });
    // 순환이 없으면 왼쪽 여백 없이 0 에서 시작한다
    expect(figure.querySelector("svg")!.getAttribute("viewBox")).toMatch(
      /^0 0 /,
    );
    const boxes = Array.from(figure.querySelectorAll("[data-flow-box='top']"));
    expect(boxes).toHaveLength(2);
    // 앞 흐름이 위 상자 — 갈라지기 전 흐름 표시, 상자는 그 타임라인으로
    expect(
      within(boxes[0] as HTMLElement).getByRole("link", { name: "법안 발의" }),
    ).toHaveAttribute("href", "/storylines/101");
    expect(boxes[0]).toHaveTextContent("잠잠");
    expect(boxes[0]).toHaveTextContent("갈라지기 전 흐름");
    expect(boxes[0]).not.toHaveTextContent("하위");
    // 글 없는 갈래는 대체 제목, 하위 수를 보인다
    expect(
      within(boxes[1] as HTMLElement).getByRole("link", {
        name: "아직 정리되지 않은 갈래",
      }),
    ).toHaveAttribute("href", "/storylines/102");
    expect(boxes[1]).toHaveTextContent("진행 · 하위 2");
    expect(boxes[1]).not.toHaveTextContent("갈라지기 전 흐름");
    // 갈라진 다른 갈래 — 정리된 흐름은 개인 흐름 화면 링크, 정리 없는 갈래는 수만
    const branches = within(figure).getByRole("list", { name: "다른 갈래" });
    expect(
      within(branches).getByRole("link", { name: "헌법 소원 공방" }),
    ).toHaveAttribute("href", "/user-storylines/8");
    expect(branches).toHaveTextContent("다른 갈래 1개");
  });

  it("꼭대기 사이 이어짐이 순환하면 돌아가는 고리 자리를 그림 왼쪽에 둔다", async () => {
    const cycling = (storylineId: number, after: number) => ({
      storylineId,
      state: "ACTIVE" as const,
      title: `갈래 ${storylineId}`,
      summary: null,
      recent: null,
      descendants: 0,
      next: [{ storylineId: after, inFlow: true, userStorylines: [] }],
    });
    renderRoutes(ROUTES, "/user-storylines/3", {
      "GET /api/user-storylines/3": () =>
        json(userDetail(3, { tops: [cycling(101, 102), cycling(102, 101)] })),
      "GET /api/user-storylines/3/items": NO_ITEMS,
      "GET /api/storyline-subscriptions/states": UNTRACKED,
    });

    const figure = await screen.findByRole("figure", { name: "흐름 그림" });
    // 순환 고리는 상자 왼쪽 바깥으로 돌아가므로 그 자리만큼 왼쪽에서 시작한다(대조는 위 시험의 0 시작)
    expect(figure.querySelector("svg")!.getAttribute("viewBox")).toMatch(
      /^-28 0 /,
    );
  });

  it("지난 다이제스트 항목을 날짜 화면 링크와 함께 보이고, 더 보기는 받은 커서 두 값을 그대로 넘긴다", async () => {
    const { server } = renderRoutes(ROUTES, "/user-storylines/3", {
      "GET /api/user-storylines/3": () => json(userDetail(3)),
      "GET /api/user-storylines/3/items": (request) =>
        new URL(request.url).searchParams.has("beforeDate")
          ? json({
              items: [{ date: "2026-11-02", kind: "HEADLINE", title: null }],
              next: null,
            })
          : json({
              items: [
                {
                  date: "2026-11-04",
                  kind: "TOP_STORY",
                  title: "협의체 재가동",
                },
              ],
              next: { beforeDate: "2026-11-04", beforePosition: 2 },
            }),
      "GET /api/storyline-subscriptions/states": UNTRACKED,
    });

    const list = await screen.findByRole("list", {
      name: "이 흐름의 지난 다이제스트 항목",
    });
    const first = within(list).getByRole("listitem");
    expect(first).toHaveTextContent("주요 뉴스 협의체 재가동");
    expect(within(first).getByRole("link")).toHaveAttribute(
      "href",
      "/digests/2026-11-04",
    );

    await userEvent.click(screen.getByRole("button", { name: "더 보기" }));
    const rows = await within(list).findAllByRole("listitem");
    expect(rows).toHaveLength(2);
    expect(rows[1]).toHaveTextContent("헤드라인 제목 없는 항목");
    expect(within(rows[1]!).getByRole("link")).toHaveAttribute(
      "href",
      "/digests/2026-11-02",
    );
    expect(
      server.requests
        .filter((r) => r.path === "/api/user-storylines/3/items")
        .map((r) => r.search),
    ).toEqual(["", "?beforeDate=2026-11-04&beforePosition=2"]);
    expect(screen.queryByRole("button", { name: "더 보기" })).toBeNull();
  });

  it("묶인 항목이 없으면 그렇게 알린다", async () => {
    renderRoutes(ROUTES, "/user-storylines/3", {
      "GET /api/user-storylines/3": () => json(userDetail(3)),
      "GET /api/user-storylines/3/items": NO_ITEMS,
      "GET /api/storyline-subscriptions/states": UNTRACKED,
    });

    expect(
      await screen.findByText(
        "아직 이 흐름에 묶인 다이제스트 항목이 없습니다.",
      ),
    ).toBeInTheDocument();
  });

  it("맨 아래에 마지막 정리의 모델 · 토큰을 보이고, 여러 번 정리했으면 모두 합친 토큰을 한 줄 더 보인다", async () => {
    renderRoutes(ROUTES, "/user-storylines/3", {
      "GET /api/user-storylines/3": () =>
        json(
          userDetail(3, {
            usage: {
              provider: "anthropic",
              model: "claude-sonnet-5-5",
              inputTokens: 1200,
              outputTokens: 340,
              calls: 4,
              totalInputTokens: 15300,
              totalOutputTokens: 2100,
            },
          }),
        ),
      "GET /api/user-storylines/3/items": NO_ITEMS,
      "GET /api/storyline-subscriptions/states": UNTRACKED,
    });

    expect(
      await screen.findByText(
        /^모델 claude-sonnet-5-5 · 입력 토큰 1,200 · 출력 토큰 340 · 정리 /,
      ),
    ).toBeInTheDocument();
    expect(
      screen.getByText(
        "이 흐름을 4번 정리했고, 고쳐 쓰거나 실패한 것까지 모두 입력 토큰 15,300 · 출력 토큰 2,100을 썼습니다.",
      ),
    ).toBeInTheDocument();
  });

  it("한 번만 정리했으면 합친 토큰 줄을 두지 않는다", async () => {
    renderRoutes(ROUTES, "/user-storylines/3", {
      "GET /api/user-storylines/3": () => json(userDetail(3)),
      "GET /api/user-storylines/3/items": NO_ITEMS,
      "GET /api/storyline-subscriptions/states": UNTRACKED,
    });

    await screen.findByText(/^모델 claude-sonnet-5-5/);
    expect(screen.queryByText(/이 흐름을 .*번 정리했고/)).toBeNull();
  });

  it("흐름 추적 버튼은 그 흐름의 추적 대상 스토리라인으로 추적한다", async () => {
    const { server } = renderRoutes(ROUTES, "/user-storylines/3", {
      "GET /api/user-storylines/3": () => json(userDetail(3)),
      "GET /api/user-storylines/3/items": NO_ITEMS,
      ...subscriptionHandlers([], [103]),
    });

    await userEvent.click(
      await screen.findByRole("button", { name: "흐름 추적" }),
    );
    expect(
      await screen.findByRole("button", { name: "추적 중" }),
    ).toBeInTheDocument();
    expect(
      server.requests
        .filter((r) => r.method !== "GET")
        .map((r) => `${r.method} ${r.path}`),
    ).toEqual(["PUT /api/storyline-subscriptions/103"]);
  });

  it("없는 흐름이면 그렇게 알리고 항목을 읽지 않는다", async () => {
    const { server } = renderRoutes(ROUTES, "/user-storylines/99", {
      "GET /api/user-storylines/99": () => problem(404, "없는 흐름"),
    });

    expect(await screen.findByRole("alert")).toHaveTextContent(
      "찾을 수 없는 흐름입니다.",
    );
    expect(
      server.requests.filter((r) => r.path.endsWith("/items")),
    ).toHaveLength(0);
  });

  it("경로가 ID 꼴이 아니면 요청 없이 없는 흐름으로 알린다", async () => {
    const { server } = renderRoutes(ROUTES, "/user-storylines/abc", {});

    expect(await screen.findByRole("alert")).toHaveTextContent(
      "찾을 수 없는 흐름입니다.",
    );
    expect(server.requests).toHaveLength(0);
  });

  it("읽지 못하면 그렇게 알린다", async () => {
    renderRoutes(ROUTES, "/user-storylines/3", {
      "GET /api/user-storylines/3": () => problem(500, "오류"),
    });

    expect(await screen.findByRole("alert")).toHaveTextContent(
      "흐름을 불러오지 못했습니다.",
    );
  });
});
