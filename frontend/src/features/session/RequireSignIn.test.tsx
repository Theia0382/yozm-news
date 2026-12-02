import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { createMemoryRouter } from "react-router";
import { RouterProvider } from "react-router/dom";
import { describe, expect, it } from "vitest";
import { RequireSignIn } from "@/features/session/RequireSignIn";
import { ApiClientContext, createApiClient } from "@/shared/api/client";
import type { components } from "@/shared/api/schema";
import {
  fakeServer,
  json,
  noContent,
  problem,
  TEST_BASE_URL,
} from "@/test/fakeServer";

type Me = components["schemas"]["MeResponse"];

const ANONYMOUS: Me = {
  result: "ANONYMOUS",
  userId: null,
  email: null,
  displayName: null,
  role: null,
  passwordChangeRequired: false,
  llmKeyRequired: false,
};

const SIGNED_IN: Me = {
  result: "SIGNED_IN",
  userId: 7,
  email: "alice@example.com",
  displayName: "앨리스",
  role: "USER",
  passwordChangeRequired: false,
  llmKeyRequired: false,
};

function renderGuarded(
  entry: string,
  me: () => Response,
  signOut: () => Response = noContent,
  unread: () => Response = () => json({ count: 0 }),
  {
    queryClient = new QueryClient({
      defaultOptions: { queries: { retry: false } },
    }),
  }: { queryClient?: QueryClient } = {},
) {
  let signedOut = false;
  const server = fakeServer({
    "GET /api/me": () => (signedOut ? json(ANONYMOUS) : me()),
    "DELETE /api/session": () => {
      const response = signOut();
      signedOut = response.ok;
      return response;
    },
    "GET /api/notices/unread-count": unread,
  });
  const router = createMemoryRouter(
    [
      {
        element: <RequireSignIn />,
        children: [
          { path: "/", element: <p>첫 화면</p> },
          { path: "/digest", element: <p>다이제스트</p> },
          { path: "/settings", element: <p>다이제스트 탭</p> },
          { path: "/settings/keys", element: <p>LLM 키 탭</p> },
          { path: "/settings/account", element: <p>계정 탭</p> },
          { path: "/notices", element: <p>알림 화면</p> },
          { path: "/interests", element: <p>관심 설정 화면</p> },
          { path: "/storylines", element: <p>스토리라인 화면</p> },
          {
            path: "/storylines/subscriptions",
            element: <p>내 구독 화면</p>,
          },
          { path: "/password", element: <p>비밀번호 변경 화면</p> },
        ],
      },
      { path: "/login", element: <p>로그인 화면</p> },
    ],
    { initialEntries: [entry] },
  );
  render(
    <QueryClientProvider client={queryClient}>
      <ApiClientContext.Provider
        value={createApiClient({ baseUrl: TEST_BASE_URL, fetch: server.fetch })}
      >
        <RouterProvider router={router} />
      </ApiClientContext.Provider>
    </QueryClientProvider>,
  );
  return { server, router };
}

describe("RequireSignIn", () => {
  it("로그인하지 않았으면 돌아올 주소를 달아 로그인 화면으로 보낸다", async () => {
    const { router } = renderGuarded("/digest?d=2026-11-13", () =>
      json(ANONYMOUS),
    );

    expect(await screen.findByText("로그인 화면")).toBeInTheDocument();
    expect(router.state.location.search).toBe(
      "?next=%2Fdigest%3Fd%3D2026-11-13",
    );
    expect(screen.queryByText("다이제스트")).not.toBeInTheDocument();
  });

  it("로그인했으면 설정 링크 · 이름 · 로그아웃을 두고 화면을 보인다", async () => {
    renderGuarded("/digest", () => json(SIGNED_IN));

    expect(await screen.findByText("다이제스트")).toBeInTheDocument();
    expect(screen.getByText("앨리스")).toBeInTheDocument();
    expect(screen.getByRole("link", { name: "설정" })).toHaveAttribute(
      "href",
      "/settings",
    );
  });

  it("알림 바로 다음에 홈 링크를 두고 오늘 다이제스트 링크는 다이제스트 홈으로 간다", async () => {
    renderGuarded("/digest", () => json(SIGNED_IN));

    await screen.findByText("다이제스트");
    expect(screen.getByRole("link", { name: "홈" })).toHaveAttribute(
      "href",
      "/",
    );
    expect(
      screen.getByRole("link", { name: "오늘 다이제스트" }),
    ).toHaveAttribute("href", "/today");
    const names = within(screen.getByRole("banner"))
      .getAllByRole("link")
      .map((link) => link.textContent);
    expect(names.slice(0, 3)).toEqual(["알림", "홈", "오늘 다이제스트"]);
  });

  it("사건 흐름 링크를 머리줄에 둔다", async () => {
    renderGuarded("/", () => json(SIGNED_IN));

    await screen.findByText("첫 화면");
    expect(screen.getByRole("link", { name: "사건 흐름" })).toHaveAttribute(
      "href",
      "/storylines",
    );
  });

  it("관심사 히스토리 링크를 머리줄에 둔다", async () => {
    renderGuarded("/", () => json(SIGNED_IN));

    await screen.findByText("첫 화면");
    expect(
      screen.getByRole("link", { name: "관심사 히스토리" }),
    ).toHaveAttribute("href", "/interest-history");
  });

  it("변화 리포트 링크를 머리줄에 둔다", async () => {
    renderGuarded("/", () => json(SIGNED_IN));

    await screen.findByText("첫 화면");
    expect(screen.getByRole("link", { name: "변화 리포트" })).toHaveAttribute(
      "href",
      "/reports",
    );
  });

  it("머리줄에 LLM 키 링크를 두지 않는다 — LLM 키는 설정의 탭이다", async () => {
    renderGuarded("/digest", () => json(SIGNED_IN));

    expect(await screen.findByText("다이제스트")).toBeInTheDocument();
    const header = within(screen.getByRole("banner"));
    expect(header.getByRole("link", { name: "설정" })).toHaveAttribute(
      "href",
      "/settings",
    );
    expect(
      header.queryByRole("link", { name: "LLM 키" }),
    ).not.toBeInTheDocument();
  });

  it("운영자 계정이면 머리줄에 운영자 화면 링크를 둔다", async () => {
    renderGuarded("/digest", () => json({ ...SIGNED_IN, role: "ADMIN" }));

    expect(await screen.findByText("다이제스트")).toBeInTheDocument();
    expect(screen.getByRole("link", { name: "운영자" })).toHaveAttribute(
      "href",
      "/admin",
    );
  });

  it("사용자 계정이면 운영자 화면 링크가 없다", async () => {
    renderGuarded("/digest", () => json(SIGNED_IN));

    expect(await screen.findByText("다이제스트")).toBeInTheDocument();
    expect(
      screen.queryByRole("link", { name: "운영자" }),
    ).not.toBeInTheDocument();
  });

  it("비밀번호를 바꿔야 하는 운영자 계정에도 운영자 화면 링크가 없다", async () => {
    renderGuarded("/password", () =>
      json({ ...SIGNED_IN, role: "ADMIN", passwordChangeRequired: true }),
    );

    expect(await screen.findByText("비밀번호 변경 화면")).toBeInTheDocument();
    expect(
      screen.queryByRole("link", { name: "운영자" }),
    ).not.toBeInTheDocument();
  });

  it.each(["/", "/digest", "/storylines", "/storylines/subscriptions"])(
    "LLM 키가 없으면 %s 로 와도 설정의 LLM 키 탭으로 보낸다",
    async (entry) => {
      const { router } = renderGuarded(entry, () =>
        json({ ...SIGNED_IN, llmKeyRequired: true }),
      );

      expect(await screen.findByText("LLM 키 탭")).toBeInTheDocument();
      expect(router.state.location.pathname).toBe("/settings/keys");
      expect(screen.queryByText("다이제스트")).not.toBeInTheDocument();
      expect(screen.queryByText("첫 화면")).not.toBeInTheDocument();
      expect(screen.queryByText("스토리라인 화면")).not.toBeInTheDocument();
      expect(screen.queryByText("내 구독 화면")).not.toBeInTheDocument();
    },
  );

  it.each([
    ["/settings", "다이제스트 탭"],
    ["/settings/keys", "LLM 키 탭"],
    ["/settings/account", "계정 탭"],
    ["/password", "비밀번호 변경 화면"],
    ["/notices", "알림 화면"],
    ["/interests", "관심 설정 화면"],
  ])(
    "LLM 키가 없어도 %s 에는 가고 머리줄에 알림 · 관심 설정 · 설정 링크를 둔다",
    async (entry, text) => {
      const { router } = renderGuarded(entry, () =>
        json({ ...SIGNED_IN, llmKeyRequired: true }),
      );

      expect(await screen.findByText(text)).toBeInTheDocument();
      expect(router.state.location.pathname).toBe(entry);
      const header = within(screen.getByRole("banner"));
      expect(header.getByRole("link", { name: "알림" })).toBeInTheDocument();
      expect(header.getByRole("link", { name: "관심 설정" })).toHaveAttribute(
        "href",
        "/interests",
      );
      expect(header.getByRole("link", { name: "설정" })).toHaveAttribute(
        "href",
        "/settings",
      );
      expect(
        header.queryByRole("link", { name: "LLM 키" }),
      ).not.toBeInTheDocument();
    },
  );

  it("비밀번호를 바꿔야 하면 LLM 키가 없어도 비밀번호 변경 화면이 먼저다", async () => {
    const { router } = renderGuarded("/settings/keys", () =>
      json({
        ...SIGNED_IN,
        passwordChangeRequired: true,
        llmKeyRequired: true,
      }),
    );

    expect(await screen.findByText("비밀번호 변경 화면")).toBeInTheDocument();
    expect(router.state.location.pathname).toBe("/password");
    expect(
      screen.queryByRole("link", { name: "설정" }),
    ).not.toBeInTheDocument();
  });

  it("로그아웃하면 세션을 지우고 로그인 화면으로 가며 보호 화면을 다시 보이지 않는다", async () => {
    const { server, router } = renderGuarded("/digest", () => json(SIGNED_IN));
    const user = userEvent.setup();

    await user.click(await screen.findByRole("button", { name: "로그아웃" }));

    expect(await screen.findByText("로그인 화면")).toBeInTheDocument();
    expect(
      server.requests.some(
        (r) => r.method === "DELETE" && r.path === "/api/session",
      ),
    ).toBe(true);

    await router.navigate(-1);
    expect(await screen.findByText("로그인 화면")).toBeInTheDocument();
    expect(screen.queryByText("다이제스트")).not.toBeInTheDocument();
  });

  it("로그아웃하면 조회 캐시를 모두 버린다", async () => {
    const queryClient = new QueryClient({
      defaultOptions: { queries: { retry: false } },
    });
    queryClient.setQueryData(["admin", "accounts"], ["운영자 데이터"]);
    renderGuarded("/digest", () => json(SIGNED_IN), noContent, undefined, {
      queryClient,
    });
    const user = userEvent.setup();

    await user.click(await screen.findByRole("button", { name: "로그아웃" }));

    expect(await screen.findByText("로그인 화면")).toBeInTheDocument();
    expect(queryClient.getQueryData(["admin", "accounts"])).toBeUndefined();
  });

  it("로그아웃이 거부되면 로그인한 화면에 남아 알린다", async () => {
    const { server, router } = renderGuarded(
      "/digest",
      () => json(SIGNED_IN),
      () => problem(403, "요청 보호 토큰이 없거나 맞지 않는다"),
    );
    const user = userEvent.setup();

    await user.click(await screen.findByRole("button", { name: "로그아웃" }));

    expect(await screen.findByRole("alert")).toHaveTextContent(
      "로그아웃하지 못했습니다. 다시 시도해 주세요.",
    );
    expect(router.state.location.pathname).toBe("/digest");
    expect(screen.getByText("다이제스트")).toBeInTheDocument();
    expect(
      server.requests.filter((r) => r.method === "GET" && r.path === "/api/me"),
    ).toHaveLength(2);
  });

  it("안 읽은 알림 수를 알림 링크에 붙인다", async () => {
    renderGuarded(
      "/digest",
      () => json(SIGNED_IN),
      noContent,
      () => json({ count: 3 }),
    );

    const link = await screen.findByRole("link", { name: "알림, 안 읽음 3개" });
    expect(link).toHaveTextContent("알림 3");
    expect(link).toHaveAttribute("href", "/notices");
  });

  it("안 읽은 알림이 없으면 수 없이 알림만 보인다", async () => {
    const { server } = renderGuarded("/digest", () => json(SIGNED_IN));

    expect(await screen.findByText("다이제스트")).toBeInTheDocument();
    await waitFor(() =>
      expect(
        server.requests.filter((r) => r.path === "/api/notices/unread-count"),
      ).toHaveLength(1),
    );
    expect(screen.getByRole("link", { name: "알림" })).toHaveTextContent(
      /^알림$/,
    );
  });

  it("수를 읽지 못하면 수 없이 알림만 보인다", async () => {
    const { server } = renderGuarded(
      "/digest",
      () => json(SIGNED_IN),
      noContent,
      () => problem(500, "서버 오류"),
    );

    expect(await screen.findByText("다이제스트")).toBeInTheDocument();
    await waitFor(() =>
      expect(
        server.requests.filter((r) => r.path === "/api/notices/unread-count"),
      ).not.toHaveLength(0),
    );
    expect(screen.getByRole("link", { name: "알림" })).toHaveTextContent(
      /^알림$/,
    );
  });

  it("안 읽은 알림이 99개를 넘으면 99+ 로 줄인다", async () => {
    renderGuarded(
      "/digest",
      () => json(SIGNED_IN),
      noContent,
      () => json({ count: 150 }),
    );

    expect(
      await screen.findByRole("link", { name: "알림, 안 읽음 150개" }),
    ).toHaveTextContent("알림 99+");
  });

  it("화면을 옮기면 안 읽은 알림 수를 다시 읽고, 같은 화면에서는 다시 읽지 않는다", async () => {
    let count = 0;
    const { server, router } = renderGuarded(
      "/",
      () => json(SIGNED_IN),
      noContent,
      () => json({ count }),
    );
    const unreadRequests = () =>
      server.requests.filter((r) => r.path === "/api/notices/unread-count");

    expect(await screen.findByText("첫 화면")).toBeInTheDocument();
    await waitFor(() => expect(unreadRequests()).toHaveLength(1));
    await router.navigate("/?again=1");
    expect(await screen.findByText("첫 화면")).toBeInTheDocument();
    expect(unreadRequests()).toHaveLength(1);

    count = 2;
    await router.navigate("/digest");

    expect(
      await screen.findByRole("link", { name: "알림, 안 읽음 2개" }),
    ).toBeInTheDocument();
    expect(unreadRequests()).toHaveLength(2);
  });

  it("로그인하지 않았으면 안 읽은 알림 수를 묻지 않는다", async () => {
    const { server } = renderGuarded("/digest", () => json(ANONYMOUS));

    expect(await screen.findByText("로그인 화면")).toBeInTheDocument();
    expect(
      server.requests.filter((r) => r.path === "/api/notices/unread-count"),
    ).toHaveLength(0);
  });

  it("상태를 읽지 못하면 다시 시도를 둔다", async () => {
    renderGuarded("/", () => problem(500, "서버 오류"));

    expect(await screen.findByRole("alert")).toHaveTextContent(
      "로그인 상태를 확인하지 못했습니다.",
    );
    expect(
      screen.getByRole("button", { name: "다시 시도" }),
    ).toBeInTheDocument();
  });
});
