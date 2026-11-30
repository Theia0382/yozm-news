import { describe, expect, it } from "vitest";
import { flowLayout, needsDiagram } from "@/features/storylines/flowLayout";
import type { UserStorylineTop } from "@/features/storylines/userStorylineQueries";

/** 꼭대기 하나 — 흐름 안 뒤 꼭대기 · 흐름 밖 뒤 꼭대기(정리된 흐름 refs) */
function top(
  storylineId: number,
  inside: number[] = [],
  outside: {
    storylineId: number;
    flows?: { id: number; title: string }[];
  }[] = [],
): UserStorylineTop {
  return {
    storylineId,
    state: "ACTIVE",
    title: `갈래 ${storylineId}`,
    summary: null,
    recent: null,
    descendants: 0,
    next: [
      ...inside.map((after) => ({
        storylineId: after,
        inFlow: true,
        userStorylines: [],
      })),
      ...outside.map((after) => ({
        storylineId: after.storylineId,
        inFlow: false,
        userStorylines: after.flows ?? [],
      })),
    ],
  };
}

/** 꼭대기 상자의 [ID, 층, 자리] */
function places(tops: UserStorylineTop[]): [number, number, number][] {
  return flowLayout(tops)
    .boxes.filter((box) => box.kind === "top")
    .map((box) => [box.top.storylineId, box.layer, box.slot]);
}

describe("flowLayout", () => {
  it("이어짐 사슬은 앞에서부터 층 하나씩 내려간다", () => {
    const layout = flowLayout([top(30), top(10, [20]), top(20, [30])]);

    expect(places([top(30), top(10, [20]), top(20, [30])])).toEqual([
      [10, 0, 0],
      [20, 1, 0],
      [30, 2, 0],
    ]);
    expect(layout.layers).toBe(3);
    expect(layout.slots).toBe(1);
    expect(layout.edges).toEqual([
      { from: 10, to: 20, back: false },
      { from: 20, to: 30, back: false },
    ]);
  });

  it("두 앞 흐름이 만나면 층은 가장 긴 길을 따르고 한 층 안은 ID 순이다", () => {
    // 10 → 20 → 40, 30 → 40 — 40 은 긴 길(10 → 20)을 따라 층 2
    const tops = [top(10, [20]), top(20, [40]), top(30, [40]), top(40)];

    expect(places(tops)).toEqual([
      [10, 0, 0],
      [30, 0, 1],
      [20, 1, 0],
      [40, 2, 0],
    ]);
  });

  it("꼭대기로 올린 이어짐이 순환해도 끝나고 돌아가는 고리는 back 이다", () => {
    // 10 → 20 → 10 — 깊이 우선으로 10 부터 걸어 20 → 10 이 돌아가는 고리
    const layout = flowLayout([top(10, [20]), top(20, [10])]);

    expect(layout.edges).toEqual([
      { from: 10, to: 20, back: false },
      { from: 20, to: 10, back: true },
    ]);
    expect(places([top(10, [20]), top(20, [10])])).toEqual([
      [10, 0, 0],
      [20, 1, 0],
    ]);
  });

  it("자기 자신이나 받은 꼭대기에 없는 꼭대기로 가는 흐름 안 고리는 그리지 않는다", () => {
    // 10 → 10(자기 고리), 10 → 99(꼭대기 줄에 없음 — 맞추기 전의 늦은 저장 행), 10 → 20
    const layout = flowLayout([top(10, [10, 99, 20]), top(20)]);

    expect(layout.edges).toEqual([{ from: 10, to: 20, back: false }]);
    expect(places([top(10, [10, 99, 20]), top(20)])).toEqual([
      [10, 0, 0],
      [20, 1, 0],
    ]);
  });

  it("흐름 밖으로 갈라진 갈래는 그 꼭대기 바로 뒤 자리에 정리된 흐름과 나머지 수로 묶인다", () => {
    const tops = [
      top(
        10,
        [20],
        [
          { storylineId: 50, flows: [{ id: 7, title: "다른 흐름" }] },
          { storylineId: 60 },
          { storylineId: 70 },
        ],
      ),
      top(20),
    ];
    const layout = flowLayout(tops);

    expect(layout.boxes).toEqual([
      expect.objectContaining({ kind: "top", layer: 0, slot: 0, forks: true }),
      {
        kind: "branches",
        from: 10,
        layer: 0,
        slot: 1,
        flows: [{ id: 7, title: "다른 흐름" }],
        others: 2,
      },
      expect.objectContaining({ kind: "top", layer: 1, slot: 0, forks: false }),
    ]);
    expect(layout.slots).toBe(2);
    // 흐름 밖 갈래는 층 계산 고리에 들지 않는다
    expect(layout.edges).toEqual([{ from: 10, to: 20, back: false }]);
  });

  it("같은 흐름이 여러 갈래에 들면 한 번만 싣는다", () => {
    const layout = flowLayout([
      top(
        10,
        [],
        [
          {
            storylineId: 50,
            flows: [
              { id: 9, title: "나" },
              { id: 7, title: "가" },
            ],
          },
          { storylineId: 60, flows: [{ id: 7, title: "가" }] },
        ],
      ),
    ]);

    expect(layout.boxes[1]).toEqual(
      expect.objectContaining({
        flows: [
          { id: 7, title: "가" },
          { id: 9, title: "나" },
        ],
        others: 0,
      }),
    );
  });
});

describe("needsDiagram", () => {
  it("꼭대기가 둘 이상이거나 흐름 밖 갈래가 있을 때만 그린다", () => {
    expect(needsDiagram([top(10)])).toBe(false);
    expect(needsDiagram([top(10, [20]), top(20)])).toBe(true);
    expect(needsDiagram([top(10, [], [{ storylineId: 50 }])])).toBe(true);
  });
});
