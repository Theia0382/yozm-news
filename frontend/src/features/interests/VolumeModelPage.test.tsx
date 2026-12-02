import { screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { afterEach, describe, expect, it, vi } from "vitest";
import {
  type InterestModel,
  type InterestVolume,
} from "@/features/interests/interestQueries";
import { VolumeModelPage } from "@/features/interests/VolumeModelPage";
import { RequireSignIn } from "@/features/session/RequireSignIn";
import { json, problem, type Handler } from "@/test/fakeServer";
import { bodiesOf, renderRoutes, SIGNED_IN_ME } from "@/test/renderRoutes";

/** 새 계정의 분량 — 보통 · 큰 화제 3 · 요약 길이 보통 */
const VOLUME: InterestVolume = {
  volume: "NORMAL",
  customCount: null,
  bigSlots: 3,
  summaryLength: "NORMAL",
  presets: [
    { volume: "FEW", count: 20 },
    { volume: "NORMAL", count: 40 },
    { volume: "MANY", count: 60 },
  ],
  countRange: { min: 10, max: 100 },
  bigSlotRange: { min: 0, max: 10 },
  summaryLengths: ["SHORT", "NORMAL", "DETAILED"],
};

const NO_KEY_MODEL: InterestModel = {
  choosable: [],
  chosen: null,
  effective: null,
  reason: "NOT_CHOSEN",
  effort: "MEDIUM",
  efforts: ["LOW", "MEDIUM", "HIGH"],
};

/** 로그인 틀 안에 그린다 — 401 이면 틀이 읽는 로그인 상태를 다시 읽는지 본다 */
function renderPage(handlers: Record<string, Handler>, entry = "/settings") {
  return renderRoutes(
    [
      {
        element: <RequireSignIn />,
        children: [{ path: "/settings", element: <VolumeModelPage /> }],
      },
    ],
    entry,
    {
      "GET /api/me": () => json(SIGNED_IN_ME),
      "GET /api/notices/unread-count": () => json({ count: 0 }),
      "GET /api/interests/volume": () => json(VOLUME),
      "GET /api/interests/model": () => json(NO_KEY_MODEL),
      ...handlers,
    },
  );
}

function meRequests(server: { requests: { path: string }[] }): number {
  return server.requests.filter((r) => r.path === "/api/me").length;
}

async function section(name: string) {
  return within(await screen.findByRole("region", { name }));
}

afterEach(() => {
  delete (Element.prototype as { scrollIntoView?: unknown }).scrollIntoView;
});

describe("VolumeModelPage", () => {
  it("다이제스트 분량 · 모델 절을 이 차례로 두고 고지 링크를 단다", async () => {
    renderPage({});

    await section("모델");
    expect(
      screen.getAllByRole("heading", { level: 2 }).map((h) => h.textContent),
    ).toEqual(["다이제스트 분량", "모델"]);
    expect(
      screen.getByRole("link", {
        name: "저장하는 것과 LLM 공급자에게 보내는 것",
      }),
    ).toHaveAttribute("href", "/privacy");
  });

  it("모델 조회가 401 이면 로그인 상태를 다시 읽는다", async () => {
    const { server } = renderPage({
      "GET /api/interests/model": () => problem(401, "로그인이 필요합니다"),
    });

    await waitFor(() => expect(meRequests(server)).toBe(2));
  });

  it("두 조회가 200 이면 로그인 상태를 다시 읽지 않는다", async () => {
    const { server } = renderPage({});

    await section("모델");
    await new Promise((resolve) => setTimeout(resolve, 50));
    expect(meRequests(server)).toBe(1);
  });

  it("주소에 절의 id 가 있으면 조회가 모두 끝난 뒤 그 절로 한 번 내려간다", async () => {
    // jsdom 에는 scrollIntoView 가 없다
    const scroll = vi.fn();
    Element.prototype.scrollIntoView = scroll;
    renderPage({}, "/settings#settings-model");

    await section("모델");
    await waitFor(() => expect(scroll).toHaveBeenCalledTimes(1));
    expect((scroll.mock.contexts[0] as Element).id).toBe("settings-model");
    await new Promise((resolve) => setTimeout(resolve, 50));
    expect(scroll).toHaveBeenCalledTimes(1);
  });

  it("다른 절의 조회가 끝나기 전에는 내려가지 않는다", async () => {
    const scroll = vi.fn();
    Element.prototype.scrollIntoView = scroll;
    let release: () => void = () => {};
    const modelHeld = new Promise<void>((resolve) => {
      release = resolve;
    });
    renderPage(
      {
        "GET /api/interests/model": async () => {
          await modelHeld;
          return json(NO_KEY_MODEL);
        },
      },
      "/settings#settings-model",
    );

    await section("다이제스트 분량");
    await new Promise((resolve) => setTimeout(resolve, 50));
    expect(scroll).not.toHaveBeenCalled();
    release();
    await waitFor(() => expect(scroll).toHaveBeenCalledTimes(1));
    expect((scroll.mock.contexts[0] as Element).id).toBe("settings-model");
  });

  it("주소에 절의 id 가 없으면 내려가지 않는다", async () => {
    const scroll = vi.fn();
    Element.prototype.scrollIntoView = scroll;
    renderPage({});

    await section("모델");
    await new Promise((resolve) => setTimeout(resolve, 50));
    expect(scroll).not.toHaveBeenCalled();
  });

  it("분량은 서버가 준 단계 값과 범위로 그리고, 직접 입력은 그 단계를 고를 때만 연다", async () => {
    renderPage({});
    const volume = await section("다이제스트 분량");

    expect(
      await volume.findByRole("radio", { name: "보통 (40건)" }),
    ).toBeChecked();
    expect(
      volume.getByRole("radio", { name: "적게 (20건)" }),
    ).not.toBeChecked();
    expect(
      volume.getByRole("radio", { name: "많이 (60건)" }),
    ).not.toBeChecked();
    expect(
      volume.getByLabelText("직접 입력한 후보 수 (10 ~ 100건)"),
    ).toBeDisabled();
    expect(volume.getByLabelText("큰 화제 수 (0 ~ 10개)")).toHaveValue(3);
    expect(volume.getByRole("radio", { name: "보통" })).toBeChecked();
    expect(volume.getByRole("radio", { name: "짧게" })).not.toBeChecked();
    expect(volume.getByRole("radio", { name: "자세히" })).not.toBeChecked();
    // 최대 후보 수 · 큰 화제는 사건 단위로 안내한다
    expect(
      volume.getByText(/후보는 다이제스트에 넣을 사건/),
    ).toBeInTheDocument();
    expect(
      volume.getByText(/큰 화제 사건은 최대 후보 수의 절반을 넘지 않습니다/),
    ).toBeInTheDocument();
  });

  it("요약 길이를 골라 분량과 함께 저장한다", async () => {
    let current = VOLUME;
    const { server } = renderPage({
      "GET /api/interests/volume": () => json(current),
      "PUT /api/interests/volume": () => {
        current = { ...VOLUME, summaryLength: "DETAILED" };
        return json({ result: "SAVED", volume: current, range: null });
      },
    });
    const user = userEvent.setup();
    const volume = await section("다이제스트 분량");
    const volumeReads = () =>
      server.requests.filter(
        (r) => r.method === "GET" && r.path === "/api/interests/volume",
      ).length;

    await user.click(await volume.findByRole("radio", { name: "자세히" }));
    // 요약 길이는 주요 뉴스 요약의 길이와 함께 주요 뉴스가 되는 소식도 가른다
    expect(
      volume.getByText(
        "다이제스트의 개요와 주요 뉴스 요약을 얼마나 길게 쓸지 정합니다. 길수록 출력 토큰(비용)이 늘고 읽는 시간도 늡니다. 기사 요약문이 고른 요약 길이보다 짧은 소식은 주요 뉴스 대신 헤드라인으로 두므로, 길게 할수록 주요 뉴스가 줄 수 있습니다.",
      ),
    ).toBeInTheDocument();
    const readsBeforeSave = volumeReads();
    await user.click(volume.getByRole("button", { name: "분량 저장" }));

    expect(await volume.findByRole("status")).toHaveTextContent(
      "다이제스트 분량을 저장했습니다.",
    );
    // 저장 뒤 분량을 다시 읽는다 — 아래 선택 상태는 다시 읽은 값이다
    await waitFor(() => expect(volumeReads()).toBeGreaterThan(readsBeforeSave));
    expect(bodiesOf(server, "PUT", "/api/interests/volume")).toEqual([
      {
        volume: "NORMAL",
        customCount: null,
        bigSlots: 3,
        summaryLength: "DETAILED",
      },
    ]);
    expect(await volume.findByRole("radio", { name: "자세히" })).toBeChecked();
  });

  it("추론 강도는 키 · 고른 모델이 없어도 고르고 저장한다", async () => {
    let current = NO_KEY_MODEL;
    const { server } = renderPage({
      "GET /api/interests/model": () => json(current),
      "PUT /api/interests/effort": () => {
        current = { ...NO_KEY_MODEL, effort: "HIGH" };
        return json(current);
      },
    });
    const user = userEvent.setup();
    const model = await section("모델");

    const modelReads = () =>
      server.requests.filter(
        (r) => r.method === "GET" && r.path === "/api/interests/model",
      ).length;

    expect(await model.findByRole("radio", { name: "보통" })).toBeChecked();
    // 추론 강도는 다이제스트와 변화 리포트가 함께 쓴다
    expect(
      model.getByText(
        "다이제스트와 변화 리포트를 만들 때 모델이 얼마나 깊이 생각할지 정합니다. 높을수록 여러 기사를 종합해 쓰는 품질이 나아질 수 있지만 출력 토큰(비용)과 만드는 시간이 늡니다.",
      ),
    ).toBeInTheDocument();
    await user.click(model.getByRole("radio", { name: "높음" }));
    const readsBeforeSave = modelReads();
    await user.click(model.getByRole("button", { name: "추론 강도 저장" }));

    expect(await model.findByRole("status")).toHaveTextContent(
      "추론 강도를 저장했습니다.",
    );
    // 저장 뒤 모델 조회를 다시 읽는다 — 아래 선택 상태는 다시 읽은 값이다
    await waitFor(() => expect(modelReads()).toBeGreaterThan(readsBeforeSave));
    expect(bodiesOf(server, "PUT", "/api/interests/effort")).toEqual([
      { effort: "HIGH" },
    ]);
    expect(await model.findByRole("radio", { name: "높음" })).toBeChecked();
    // 대조 — 키가 없어 모델은 고르지 못한다는 안내는 그대로
    expect(
      model.getByRole("link", { name: "LLM 키 등록하기" }),
    ).toBeInTheDocument();
  });

  it("직접 입력한 수와 큰 화제 수를 저장하고 알린다", async () => {
    let current = VOLUME;
    const { server } = renderPage({
      "GET /api/interests/volume": () => json(current),
      "PUT /api/interests/volume": () => {
        current = { ...VOLUME, volume: "CUSTOM", customCount: 45, bigSlots: 0 };
        return json({ result: "SAVED", volume: current, range: null });
      },
    });
    const user = userEvent.setup();
    const volume = await section("다이제스트 분량");

    await user.click(await volume.findByRole("radio", { name: "직접 입력" }));
    const count = volume.getByLabelText("직접 입력한 후보 수 (10 ~ 100건)");
    expect(count).toBeEnabled();
    await user.clear(count);
    await user.type(count, "45");
    const bigSlots = volume.getByLabelText("큰 화제 수 (0 ~ 10개)");
    await user.clear(bigSlots);
    await user.type(bigSlots, "0");
    await user.click(volume.getByRole("button", { name: "분량 저장" }));

    expect(await volume.findByRole("status")).toHaveTextContent(
      "다이제스트 분량을 저장했습니다.",
    );
    expect(bodiesOf(server, "PUT", "/api/interests/volume")).toEqual([
      {
        volume: "CUSTOM",
        customCount: 45,
        bigSlots: 0,
        summaryLength: "NORMAL",
      },
    ]);
    expect(
      await volume.findByLabelText("직접 입력한 후보 수 (10 ~ 100건)"),
    ).toHaveValue(45);
  });

  it("단계를 고르면 직접 입력한 수를 보내지 않는다", async () => {
    const { server } = renderPage({
      "PUT /api/interests/volume": () =>
        json({
          result: "SAVED",
          volume: { ...VOLUME, volume: "MANY" },
          range: null,
        }),
    });
    const user = userEvent.setup();
    const volume = await section("다이제스트 분량");

    await user.click(await volume.findByRole("radio", { name: "많이 (60건)" }));
    await user.click(volume.getByRole("button", { name: "분량 저장" }));

    expect(await volume.findByRole("status")).toBeInTheDocument();
    expect(bodiesOf(server, "PUT", "/api/interests/volume")).toEqual([
      {
        volume: "MANY",
        customCount: null,
        bigSlots: 3,
        summaryLength: "NORMAL",
      },
    ]);
  });

  // 저장 결과의 범위는 조회한 범위(10 ~ 100 · 0 ~ 10)와 다르게 둔다 — 안내가 저장 결과의 범위를 읽는지 가린다
  it.each([
    [
      "COUNT_OUT_OF_RANGE",
      {
        result: "COUNT_OUT_OF_RANGE",
        volume: null,
        range: { min: 20, max: 120 },
      },
      "직접 입력한 후보 수는 20 ~ 120건이어야 합니다.",
    ],
    [
      "BIG_SLOTS_OUT_OF_RANGE",
      {
        result: "BIG_SLOTS_OUT_OF_RANGE",
        volume: null,
        range: { min: 1, max: 8 },
      },
      "큰 화제 수는 1 ~ 8개여야 합니다.",
    ],
  ] as const)(
    "분량 저장이 %s 이면 받는 범위를 알린다",
    async (_result, response, text) => {
      renderPage({ "PUT /api/interests/volume": () => json(response) });
      const user = userEvent.setup();
      const volume = await section("다이제스트 분량");

      await user.click(
        await volume.findByRole("button", { name: "분량 저장" }),
      );

      expect(await volume.findByRole("alert")).toHaveTextContent(text);
    },
  );

  it("키가 없으면 모델 대신 키 등록을 안내한다", async () => {
    renderPage({});

    const model = await section("모델");
    expect(
      await model.findByRole("link", { name: "LLM 키 등록하기" }),
    ).toHaveAttribute("href", "/settings/keys");
    expect(model.queryByLabelText("쓸 모델")).not.toBeInTheDocument();
  });

  it("쓸 수 있는 키가 없어 쓸 모델이 없으면 다이제스트를 만들지 못한다고 알린다", async () => {
    renderPage({
      "GET /api/interests/model": () =>
        json({
          choosable: [{ provider: "ANTHROPIC", id: "claude-haiku-5-5" }],
          chosen: { provider: "ANTHROPIC", id: "claude-haiku-5-5" },
          effective: null,
          reason: "KEY_INVALID",
          effort: "MEDIUM",
          efforts: ["LOW", "MEDIUM", "HIGH"],
        } satisfies InterestModel),
    });

    const model = await section("모델");
    expect(await model.findByRole("note")).toHaveTextContent(
      "고른 모델의 공급자 키가 무효입니다. 지금은 쓸 모델이 없어 다이제스트를 만들지 못합니다.",
    );
  });

  it("고른 모델을 쓸 수 없으면 까닭과 지금 쓸 모델을 보이고, 고른 모델을 저장한다", async () => {
    const { server } = renderPage({
      "GET /api/interests/model": () =>
        json({
          choosable: [
            { provider: "OPENAI", id: "gpt-5.5" },
            { provider: "OPENAI", id: "gpt-5.5-mini" },
          ],
          chosen: { provider: "ANTHROPIC", id: "claude-opus-5-5" },
          effective: { provider: "OPENAI", id: "gpt-5.5" },
          reason: "NO_KEY",
          effort: "MEDIUM",
          efforts: ["LOW", "MEDIUM", "HIGH"],
        } satisfies InterestModel),
      "PUT /api/interests/model": () => json({ result: "SAVED", model: null }),
    });
    const user = userEvent.setup();
    const model = await section("모델");

    expect(await model.findByRole("note")).toHaveTextContent(
      "고른 모델의 공급자에 등록한 키가 없습니다. 지금은 OpenAI의 gpt-5.5 모델을 씁니다.",
    );
    await user.selectOptions(
      model.getByLabelText("쓸 모델"),
      "OpenAI · gpt-5.5-mini",
    );
    await user.click(model.getByRole("button", { name: "모델 저장" }));

    expect(await model.findByRole("status")).toHaveTextContent(
      "모델을 저장했습니다.",
    );
    expect(bodiesOf(server, "PUT", "/api/interests/model")).toEqual([
      { provider: "OPENAI", modelId: "gpt-5.5-mini" },
    ]);
  });
});
