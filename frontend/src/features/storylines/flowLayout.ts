// 개인 흐름 화면의 그림 배치 — 꼭대기를 이어짐 순서의 층에 두고, 흐름 밖으로 갈라진 갈래를 그 꼭대기 옆 상자로 둔다(docs/specs/web.md web-R12).
// 배치만 정한다 — 무엇이 흐름 안인지 · 다른 정리된 흐름인지는 서버 응답(`next[].inFlow` · `userStorylines`)이 정한다.

import type { UserStorylineTop } from "@/features/storylines/userStorylineQueries";

/** 다른 정리된 흐름 하나 — 개인 흐름 화면으로 가는 손잡이 */
export type FlowRef = { id: number; title: string };

/** 그림의 상자 하나 — 꼭대기 또는 그 꼭대기에서 흐름 밖으로 갈라진 갈래 묶음 */
export type FlowBox =
  | {
      kind: "top";
      top: UserStorylineTop;
      layer: number;
      slot: number;
      forks: boolean;
    }
  | {
      kind: "branches";
      from: number;
      layer: number;
      slot: number;
      /** 그 갈래가 든 다른 정리된 흐름 — 사용자 스토리라인 ID 순, 같은 흐름은 한 번 */
      flows: FlowRef[];
      /** 정리된 흐름에 들지 않은 갈래의 수 */
      others: number;
    };

/** 꼭대기 사이 이어짐 하나 — 앞 층으로 돌아가는 고리(순환)는 `back` */
export type FlowEdge = { from: number; to: number; back: boolean };

export type FlowLayout = {
  boxes: FlowBox[];
  edges: FlowEdge[];
  /** 층 수 */
  layers: number;
  /** 한 층에 놓인 상자 수의 최댓값 */
  slots: number;
};

/**
 * 꼭대기들의 배치. 층은 흐름 안 이어짐을 앞에서 따라간 가장 긴 길의 길이다. 꼭대기로 올린 이어짐은 순환할 수 있어(docs/specs/storyline.md
 * storyline-R102), 깊이 우선으로 걷다가 지금 길에 이미 있는 꼭대기로 돌아가는 고리는 층 계산에서 빼고 `back` 으로만 남긴다. 한 층 안에서는 꼭대기
 * ID 순이고, 흐름 밖 갈래가 있는 꼭대기는 바로 뒤 자리에 그 갈래 상자를 둔다
 */
export function flowLayout(tops: UserStorylineTop[]): FlowLayout {
  const ids = tops.map((top) => top.storylineId).sort((a, b) => a - b);
  const known = new Set(ids);
  const byId = new Map(tops.map((top) => [top.storylineId, top]));
  const forward = new Map<number, number[]>();
  for (const id of ids) {
    const next = byId
      .get(id)!
      .next.filter((after) => after.inFlow && known.has(after.storylineId))
      .map((after) => after.storylineId)
      .filter((after) => after !== id)
      .sort((a, b) => a - b);
    forward.set(id, next);
  }

  // 깊이 우선으로 순환 고리를 가린다 — 지금 길(onPath)에 있는 꼭대기로 가는 고리가 back
  const edges: FlowEdge[] = [];
  const visited = new Set<number>();
  const onPath = new Set<number>();
  const walk = (id: number) => {
    visited.add(id);
    onPath.add(id);
    for (const to of forward.get(id)!) {
      if (onPath.has(to)) {
        edges.push({ from: id, to, back: true });
        continue;
      }
      edges.push({ from: id, to, back: false });
      if (!visited.has(to)) {
        walk(to);
      }
    }
    onPath.delete(id);
  };
  for (const id of ids) {
    if (!visited.has(id)) {
      walk(id);
    }
  }

  // 순환을 뺀 고리로 가장 긴 길의 층 — 들어오는 고리가 없는 꼭대기부터 차례로(칸 수 알고리즘)
  const incoming = new Map(ids.map((id) => [id, 0]));
  for (const edge of edges) {
    if (!edge.back) {
      incoming.set(edge.to, incoming.get(edge.to)! + 1);
    }
  }
  const layer = new Map(ids.map((id) => [id, 0]));
  const ready = ids.filter((id) => incoming.get(id) === 0);
  while (ready.length > 0) {
    const id = ready.shift()!;
    for (const edge of edges) {
      if (edge.back || edge.from !== id) {
        continue;
      }
      layer.set(edge.to, Math.max(layer.get(edge.to)!, layer.get(id)! + 1));
      incoming.set(edge.to, incoming.get(edge.to)! - 1);
      if (incoming.get(edge.to) === 0) {
        ready.push(edge.to);
      }
    }
  }

  const boxes: FlowBox[] = [];
  const layers = ids.length === 0 ? 0 : Math.max(...layer.values()) + 1;
  let slots = 0;
  for (let at = 0; at < layers; at += 1) {
    let slot = 0;
    for (const id of ids.filter((one) => layer.get(one) === at)) {
      const top = byId.get(id)!;
      const outside = top.next.filter((after) => !after.inFlow);
      boxes.push({
        kind: "top",
        top,
        layer: at,
        slot,
        forks: outside.length > 0,
      });
      slot += 1;
      if (outside.length > 0) {
        const flows = new Map<number, FlowRef>();
        let others = 0;
        for (const after of outside) {
          if (after.userStorylines.length === 0) {
            others += 1;
          }
          for (const ref of after.userStorylines) {
            flows.set(ref.id, { id: ref.id, title: ref.title });
          }
        }
        boxes.push({
          kind: "branches",
          from: id,
          layer: at,
          slot,
          flows: [...flows.values()].sort((a, b) => a.id - b.id),
          others,
        });
        slot += 1;
      }
    }
    slots = Math.max(slots, slot);
  }
  return { boxes, edges, layers, slots };
}

/** 그림을 그릴 만한가 — 꼭대기가 둘 이상이거나 흐름 밖으로 갈라진 갈래가 있다 */
export function needsDiagram(tops: UserStorylineTop[]): boolean {
  return (
    tops.length > 1 ||
    tops.some((top) => top.next.some((after) => !after.inFlow))
  );
}
