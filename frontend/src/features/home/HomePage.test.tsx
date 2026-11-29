import { QueryClient } from "@tanstack/react-query";
import { screen, within } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import type { DigestHome } from "@/features/digests/digestQueries";
import {
  attempt,
  day,
  home,
  shown,
  status,
} from "@/features/digests/digestTestKit";
import { HomePage } from "@/features/home/HomePage";
import type { InterestTags } from "@/features/interests/interestQueries";
import type { ReportSummary } from "@/features/reports/reportQueries";
import { summary } from "@/features/reports/reportTestKit";
import type { UserStorylineCard } from "@/features/storylines/userStorylineQueries";
import { userCard } from "@/features/storylines/storylineTestKit";
import { type Handler, json, problem } from "@/test/fakeServer";
import { renderRoutes } from "@/test/renderRoutes";

function tags(topics: string[]): InterestTags {
  return {
    tagSet: { id: 1, number: 1, topics: [], regions: [], formats: [] },
    preferences: { topics, excludedRegions: [], excludedFormats: [] },
  };
}

const WEEKLY = summary(11);
const MONTHLY = summary(21, {
  kind: "MONTH",
  firstDay: "2026-10-01",
  lastDay: "2026-10-31",
  status: "FAILED",
  failure: "PROVIDER_UNAVAILABLE",
});

type Data = {
  digest?: DigestHome;
  weekly?: ReportSummary[];
  monthly?: ReportSummary[];
  storylines?: UserStorylineCard[];
  topics?: string[];
};

/** 홈을 그린다 — 카드마다 응답을 정하고, extra 로 처리기를 덮는다 */
function renderHome(
  data: Data = {},
  extra: Record<string, Handler> = {},
  options: { queryClient?: QueryClient } = {},
) {
  const {
    digest = home(),
    weekly = [WEEKLY],
    monthly = [MONTHLY],
    storylines = [userCard(3)],
    topics = ["politics"],
  } = data;
  return renderRoutes(
    [{ path: "/", element: <HomePage /> }],
    "/",
    {
      "GET /api/digests/latest": () => json(digest),
      "GET /api/reports": (request) =>
        json({
          reports:
            new URL(request.url).searchParams.get("kind") === "MONTH"
              ? monthly
              : weekly,
          next: null,
        }),
      "GET /api/user-storylines": () => json({ userStorylines: storylines }),
      "GET /api/interests/tags": () => json(tags(topics)),
      "GET /api/topic-suggestions": () => json({ tagSetId: 1, topics: [] }),
      ...extra,
    },
    options,
  );
}

function card(name: string) {
  return screen.findByRole("article", { name });
}

describe("HomePage", () => {
  it("카드마다 그 화면으로 잇는다", async () => {
    renderHome();

    expect(
      await screen.findByRole("heading", { level: 1, name: "홈" }),
    ).toBeInTheDocument();

    const digest = within(await card("오늘 다이제스트"));
    expect(
      await digest.findByText("오늘의 흐름 <b>굵게</b>"),
    ).toBeInTheDocument();
    expect(
      digest.getByRole("link", { name: "오늘 다이제스트 보기" }),
    ).toHaveAttribute("href", "/today");

    const reports = within(await card("변화 리포트"));
    expect(
      await reports.findByRole("link", {
        name: "주간 리포트 · 2026. 11. 16. ~ 2026. 11. 22.",
      }),
    ).toHaveAttribute("href", "/reports/11");
    expect(
      reports.getByRole("link", {
        name: "월간 리포트 · 2026. 10. 01. ~ 2026. 10. 31.",
      }),
    ).toHaveAttribute("href", "/reports/21");
    // 상태 이름은 목록 화면과 같고, 내용 있음은 적지 않는다
    expect(reports.getByText("· 만들지 못함")).toBeInTheDocument();
    expect(reports.getAllByText(/^·/)).toHaveLength(1);
    expect(
      reports.getByRole("link", { name: "변화 리포트 전체" }),
    ).toHaveAttribute("href", "/reports");

    const flows = within(await card("사건 흐름"));
    expect(
      await flows.findByRole("link", { name: "의대 정원 갈등" }),
    ).toHaveAttribute("href", "/user-storylines/3");
    expect(flows.getByText("협의체가 다시 열렸다.")).toBeInTheDocument();
    // 최근 전개 이름표는 흐린 글씨로 글과 갈라 보인다
    expect(flows.getByText("최근 전개")).toHaveClass("text-muted-foreground");
    expect(flows.getByRole("link", { name: "사건 흐름 전체" })).toHaveAttribute(
      "href",
      "/storylines",
    );
  });

  it("내용이 없는 카드는 무엇을 하면 생기는지 안내한다", async () => {
    renderHome({
      digest: home({ day: null }),
      weekly: [],
      monthly: [],
      storylines: [],
    });

    const digest = within(await card("오늘 다이제스트"));
    expect(
      await digest.findByText("아직 만든 다이제스트가 없습니다."),
    ).toBeInTheDocument();
    const reports = within(await card("변화 리포트"));
    expect(
      await reports.findByText(
        "아직 받은 리포트가 없습니다. 관심 설정에서 주간 · 월간 변화 리포트를 켜면 정한 일정에 만들어집니다.",
      ),
    ).toBeInTheDocument();
    const flows = within(await card("사건 흐름"));
    expect(
      await flows.findByText(
        "아직 정리된 흐름이 없습니다. 다이제스트 항목에 좋아요를 누르거나 흐름을 추적하면, 다음 다이제스트를 받은 뒤 정리됩니다.",
      ),
    ).toBeInTheDocument();
  });

  it("한 종류의 리포트만 있으면 다른 종류는 아직 없다고 적는다", async () => {
    renderHome({ monthly: [] });

    const reports = within(await card("변화 리포트"));
    expect(
      await reports.findByText("월간 리포트는 아직 없습니다."),
    ).toBeInTheDocument();
    expect(
      reports.getByRole("link", {
        name: "주간 리포트 · 2026. 11. 16. ~ 2026. 11. 22.",
      }),
    ).toBeInTheDocument();
    expect(reports.queryByText(/아직 받은 리포트가 없습니다/)).toBeNull();
  });

  it("리포트 목록을 읽지 못해도 다른 카드는 그린다", async () => {
    renderHome(
      {},
      { "GET /api/reports": () => problem(500, "리포트 목록 실패") },
    );

    const reports = within(await card("변화 리포트"));
    expect(
      await reports.findAllByText("리포트 목록을 불러오지 못했습니다."),
    ).toHaveLength(2);
    const digest = within(await card("오늘 다이제스트"));
    expect(
      await digest.findByText("오늘의 흐름 <b>굵게</b>"),
    ).toBeInTheDocument();
    const flows = within(await card("사건 흐름"));
    expect(
      await flows.findByRole("link", { name: "의대 정원 갈등" }),
    ).toBeInTheDocument();
  });

  it("다이제스트를 읽지 못해도 다른 카드는 그린다", async () => {
    renderHome(
      {},
      { "GET /api/digests/latest": () => problem(500, "다이제스트 실패") },
      // 다이제스트 홈 조회는 운영과 같이 다시 묻는다 — 기다림만 없앤다
      {
        queryClient: new QueryClient({
          defaultOptions: { queries: { retryDelay: 0 } },
        }),
      },
    );

    const digest = within(await card("오늘 다이제스트"));
    expect(
      await digest.findByText("다이제스트를 불러오지 못했습니다."),
    ).toBeInTheDocument();
    const reports = within(await card("변화 리포트"));
    expect(
      await reports.findByRole("link", {
        name: "주간 리포트 · 2026. 11. 16. ~ 2026. 11. 22.",
      }),
    ).toBeInTheDocument();
    const flows = within(await card("사건 흐름"));
    expect(
      await flows.findByRole("link", { name: "의대 정원 갈등" }),
    ).toBeInTheDocument();
  });

  it("사건 흐름을 읽지 못해도 다른 카드는 그린다", async () => {
    renderHome(
      {},
      { "GET /api/user-storylines": () => problem(500, "흐름 실패") },
    );

    const flows = within(await card("사건 흐름"));
    expect(
      await flows.findByText("흐름을 불러오지 못했습니다."),
    ).toBeInTheDocument();
    const digest = within(await card("오늘 다이제스트"));
    expect(
      await digest.findByText("오늘의 흐름 <b>굵게</b>"),
    ).toBeInTheDocument();
    const reports = within(await card("변화 리포트"));
    expect(
      await reports.findByRole("link", {
        name: "주간 리포트 · 2026. 11. 16. ~ 2026. 11. 22.",
      }),
    ).toBeInTheDocument();
  });

  it("모두 읽으면 실패 문구가 없다", async () => {
    renderHome();

    await within(await card("오늘 다이제스트")).findByText(
      "오늘의 흐름 <b>굵게</b>",
    );
    await within(await card("사건 흐름")).findByRole("link", {
      name: "의대 정원 갈등",
    });
    await within(await card("변화 리포트")).findByRole("link", {
      name: "주간 리포트 · 2026. 11. 16. ~ 2026. 11. 22.",
    });
    expect(screen.queryByText(/불러오지 못했습니다/)).toBeNull();
  });

  it("오늘 다이제스트 카드는 개요 전문을 글자로 보이고 날짜 · 날짜 링크 없이 다이제스트 홈 링크 하나만 둔다", async () => {
    renderHome();

    const digestCard = await card("오늘 다이제스트");
    const digest = within(digestCard);
    expect(
      await digest.findByText("오늘의 흐름 <b>굵게</b>"),
    ).toBeInTheDocument();
    // 개요는 HTML 로 해석하지 않는다
    expect(digestCard.querySelector("b")).toBeNull();
    expect(digest.queryByText(/2026\. 11\. 18\./)).toBeNull();
    expect(
      digest.getAllByRole("link").map((link) => link.getAttribute("href")),
    ).toEqual(["/today"]);
    expect(
      digest.queryByText(
        "이 다이제스트가 인용한 기사가 모두 지워져 보일 내용이 없습니다.",
      ),
    ).toBeNull();
  });

  it("보이는 다이제스트의 섹션이 비면 다이제스트 화면과 같은 안내를 보인다", async () => {
    renderHome({
      digest: home({ day: day({ shown: shown({ sections: [] }) }) }),
    });

    const digest = within(await card("오늘 다이제스트"));
    expect(
      await digest.findByText(
        "이 다이제스트가 인용한 기사가 모두 지워져 보일 내용이 없습니다.",
      ),
    ).toBeInTheDocument();
  });

  it("보이는 다이제스트 없이 가장 최근 시도가 실패했으면 다이제스트 화면과 같은 문구로 알린다", async () => {
    renderHome({
      digest: home({
        day: day({
          shown: null,
          latest: attempt({
            status: "FAILED",
            failure: "PROVIDER_UNAVAILABLE",
            cause: "TEMPORARY",
          }),
        }),
      }),
    });

    const digest = within(await card("오늘 다이제스트"));
    expect(
      await digest.findByText("다이제스트를 만들지 못했습니다"),
    ).toBeInTheDocument();
    expect(
      digest.getByText(
        "공급자가 잠시 답하지 못했거나 생성이 끝나지 않았습니다. 잠시 뒤 오늘 다이제스트에서 다시 만들어 보세요.",
      ),
    ).toBeInTheDocument();
    // 날짜는 적지 않고, 보이는 다이제스트가 없으니 개요도 없다
    expect(digest.queryByText(/2026\. 11\. 18\./)).toBeNull();
    expect(digest.queryByText("오늘의 흐름 <b>굵게</b>")).toBeNull();
  });

  it("보이는 다이제스트 없이 만드는 중이면 그렇게 알린다", async () => {
    renderHome({
      digest: home({
        day: day({
          shown: null,
          latest: attempt({ status: "RUNNING", completedAt: null }),
        }),
        status: status({ inProgress: true }),
      }),
    });

    expect(
      await within(await card("오늘 다이제스트")).findByText(
        "다이제스트를 만드는 중입니다. 다 만들면 볼 수 있습니다.",
      ),
    ).toBeInTheDocument();
    const digest = within(await card("오늘 다이제스트"));
    expect(digest.queryByText(/2026\. 11\. 18\./)).toBeNull();
    expect(digest.queryByText("오늘의 흐름 <b>굵게</b>")).toBeNull();
  });

  it("보이는 다이제스트가 가장 최근 시도면 시도 알림이 없다", async () => {
    renderHome();

    const digest = within(await card("오늘 다이제스트"));
    await digest.findByText("오늘의 흐름 <b>굵게</b>");
    expect(digest.queryByRole("status")).toBeNull();
    expect(digest.queryByRole("alert")).toBeNull();
  });

  it("보이는 날짜가 오늘보다 앞서면 서버가 낸 오늘 일정 생성 시각을 알린다", async () => {
    renderHome({
      digest: home({
        day: day({ date: "2026-11-18" }),
        status: status({
          today: "2026-11-19",
          targetDate: "2026-11-19",
          regenerates: false,
          scheduledAt: "2026-11-18T22:00:00Z",
        }),
      }),
    });

    const digest = within(await card("오늘 다이제스트"));
    const note = await digest.findByText("오늘 다이제스트는 07:00에 만듭니다.");
    // 날짜 대신 오늘 안내가 개요 위에서 어제 것임을 알린다 — 다이제스트 홈과 같은 순서
    const overview = digest.getByText("오늘의 흐름 <b>굵게</b>");
    expect(
      note.compareDocumentPosition(overview) & Node.DOCUMENT_POSITION_FOLLOWING,
    ).toBeTruthy();
    expect(digest.queryByText(/2026\. 11\. 18\./)).toBeNull();
  });

  it("오늘 다이제스트가 있으면 오늘 안내를 하지 않는다", async () => {
    renderHome();

    const digest = within(await card("오늘 다이제스트"));
    await digest.findByText("오늘의 흐름 <b>굵게</b>");
    expect(digest.queryByText(/에 만듭니다/)).toBeNull();
    expect(digest.queryByText("오늘 다이제스트가 아직 없습니다.")).toBeNull();
  });

  it("쓸 모델이 없으면 LLM 키 · 관심 설정으로 안내한다", async () => {
    renderHome({ digest: home({ status: status({ usableModel: false }) }) });

    expect(
      await within(await card("오늘 다이제스트")).findByText(
        /^쓸 모델이 없어 다이제스트를 만들지 못합니다\. LLM 키와 관심 설정의 모델을 확인하세요\./,
      ),
    ).toBeInTheDocument();
  });

  it("구독한 주제가 없으면 관심 설정으로 안내한다", async () => {
    renderHome({ topics: [] });

    expect(
      await screen.findByText(
        /^구독한 주제가 없어 다이제스트에 구독 기사가 들어가지 않습니다\. 관심 있는 주제를 고르세요\./,
      ),
    ).toBeInTheDocument();
    expect(
      screen.getByRole("link", { name: "관심 설정으로 가기" }),
    ).toHaveAttribute("href", "/interests");
  });

  it("구독한 주제가 있으면 관심 설정으로 안내하지 않는다", async () => {
    const { server } = renderHome();

    await within(await card("사건 흐름")).findByRole("link", {
      name: "의대 정원 갈등",
    });
    await expect
      .poll(() => server.requests.some((r) => r.path === "/api/interests/tags"))
      .toBe(true);
    await expect
      .poll(() => screen.queryByText(/구독한 주제가 없어/))
      .toBeNull();
  });

  it("구독 제안이 있으면 홈에서 권한다", async () => {
    renderHome(
      {},
      {
        "GET /api/topic-suggestions": () =>
          json({
            tagSetId: 1,
            topics: [
              {
                key: "politics.legislature",
                name: "국회·정당·선거",
                categoryName: "정치",
              },
            ],
          }),
      },
    );

    expect(
      await screen.findByRole("heading", { name: "구독해 볼 만한 주제" }),
    ).toBeInTheDocument();
    expect(screen.getByText("정치 · 국회·정당·선거")).toBeInTheDocument();
  });

  it("사건 흐름 카드는 마지막으로 정리한 순의 앞 셋만 보인다", async () => {
    renderHome({
      storylines: [
        userCard(1, { title: "첫째 흐름" }),
        userCard(2, { title: "둘째 흐름" }),
        userCard(3, { title: "셋째 흐름" }),
        userCard(4, { title: "넷째 흐름" }),
      ],
    });

    const flows = within(await card("사건 흐름"));
    expect(
      await flows.findByRole("link", { name: "첫째 흐름" }),
    ).toBeInTheDocument();
    expect(flows.getByRole("link", { name: "둘째 흐름" })).toBeInTheDocument();
    expect(flows.getByRole("link", { name: "셋째 흐름" })).toBeInTheDocument();
    expect(flows.queryByRole("link", { name: "넷째 흐름" })).toBeNull();
  });

  it("흐름이 셋보다 적으면 모두 보인다", async () => {
    renderHome({
      storylines: [
        userCard(1, { title: "첫째 흐름" }),
        userCard(2, { title: "둘째 흐름" }),
      ],
    });

    const flows = within(await card("사건 흐름"));
    expect(
      await flows.findByRole("link", { name: "첫째 흐름" }),
    ).toBeInTheDocument();
    expect(flows.getByRole("link", { name: "둘째 흐름" })).toBeInTheDocument();
  });
});
