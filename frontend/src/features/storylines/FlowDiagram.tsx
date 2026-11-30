import { Link } from "react-router";
import { type FlowBox, flowLayout } from "@/features/storylines/flowLayout";
import {
  BEFORE_FORK,
  DIAGRAM_TITLE,
  OTHER_BRANCHES_TITLE,
  PART_UNWRITTEN,
  descendantsText,
  otherBranches,
  storylinePath,
  userStorylinePath,
} from "@/features/storylines/storylineTexts";
import type { UserStorylineTop } from "@/features/storylines/userStorylineQueries";
import { storylineStateLabels } from "@/shared/lib/storylineState";

/** 상자 크기와 간격 — viewBox 단위. 그림 전체가 화면 폭에 맞춰 줄어든다 */
const BOX_WIDTH = 180;
const BOX_HEIGHT = 96;
const GAP_X = 28;
const GAP_Y = 44;
const PAD = 8;

function x(slot: number): number {
  return PAD + slot * (BOX_WIDTH + GAP_X);
}

function y(layer: number): number {
  return PAD + layer * (BOX_HEIGHT + GAP_Y);
}

/**
 * 개인 흐름 화면의 그림 — 꼭대기 상자를 이어짐 순서의 층으로 위에서 아래로 놓고, 이어짐을 화살표로, 흐름 밖으로 갈라진 갈래를 그 꼭대기 옆 상자로
 * 그린다(docs/specs/web.md web-R12). SVG 의 viewBox 로 화면 폭에 맞춰 줄어 가로로 넘치지 않는다. 꼭대기 상자는 그 공용 타임라인으로, 다른
 * 정리된 흐름은 그 개인 흐름 화면으로 간다
 */
export function FlowDiagram({ tops }: { tops: UserStorylineTop[] }) {
  const layout = flowLayout(tops);
  const width =
    PAD * 2 + layout.slots * BOX_WIDTH + Math.max(0, layout.slots - 1) * GAP_X;
  const height =
    PAD * 2 +
    layout.layers * BOX_HEIGHT +
    Math.max(0, layout.layers - 1) * GAP_Y;
  // 순환 고리는 상자 왼쪽 바깥으로 돌아 올라간다 — 그 자리를 그림 왼쪽에 둔다(없으면 잘린다)
  const margin = layout.edges.some((edge) => edge.back) ? GAP_X : 0;
  const place = new Map<number, { layer: number; slot: number }>();
  for (const box of layout.boxes) {
    if (box.kind === "top") {
      place.set(box.top.storylineId, box);
    }
  }
  return (
    <figure aria-label={DIAGRAM_TITLE} className="space-y-2">
      <figcaption className="text-lg font-semibold">{DIAGRAM_TITLE}</figcaption>
      <svg
        role="presentation"
        viewBox={`${-margin} 0 ${width + margin} ${height}`}
        width="100%"
        style={{ maxWidth: width + margin }}
        className="block h-auto"
      >
        <defs>
          <marker
            id="flow-arrow"
            viewBox="0 0 10 10"
            refX="10"
            refY="5"
            markerWidth="6"
            markerHeight="6"
            orient="auto-start-reverse"
          >
            <path d="M 0 0 L 10 5 L 0 10 z" className="fill-muted-foreground" />
          </marker>
        </defs>
        {layout.edges.map((edge) => {
          const from = place.get(edge.from)!;
          const to = place.get(edge.to)!;
          const x1 = x(from.slot) + BOX_WIDTH / 2;
          const y1 = y(from.layer) + BOX_HEIGHT;
          const x2 = x(to.slot) + BOX_WIDTH / 2;
          const y2 = y(to.layer);
          // 순환 고리는 상자 왼쪽으로 돌아 올라가는 곡선 — 층 계산에 들지 않은 고리다
          const d = edge.back
            ? `M ${x(from.slot)} ${y(from.layer) + BOX_HEIGHT / 2} C ${x(from.slot) - GAP_X} ${y(from.layer) + BOX_HEIGHT / 2}, ${x(to.slot) - GAP_X} ${y(to.layer) + BOX_HEIGHT / 2}, ${x(to.slot)} ${y(to.layer) + BOX_HEIGHT / 2}`
            : `M ${x1} ${y1} L ${x2} ${y2}`;
          return (
            <path
              key={`${edge.from}-${edge.to}`}
              d={d}
              fill="none"
              strokeWidth="1.5"
              className="stroke-muted-foreground"
              markerEnd="url(#flow-arrow)"
            />
          );
        })}
        {layout.boxes.map((box) => (
          <Box key={boxKey(box)} box={box} place={place} />
        ))}
      </svg>
    </figure>
  );
}

function boxKey(box: FlowBox): string {
  return box.kind === "top"
    ? `top-${box.top.storylineId}`
    : `branches-${box.from}`;
}

function Box({
  box,
  place,
}: {
  box: FlowBox;
  place: Map<number, { layer: number; slot: number }>;
}) {
  const left = x(box.slot);
  const top = y(box.layer);
  if (box.kind === "top") {
    return (
      <foreignObject x={left} y={top} width={BOX_WIDTH} height={BOX_HEIGHT}>
        <div
          data-flow-box="top"
          className="h-full space-y-1 overflow-hidden rounded-md border border-input bg-background p-2 text-xs"
        >
          <Link
            to={storylinePath(box.top.storylineId)}
            title={box.top.title ?? PART_UNWRITTEN}
            className="line-clamp-2 font-medium break-words underline"
          >
            {box.top.title ?? PART_UNWRITTEN}
          </Link>
          <p className="text-muted-foreground">
            {storylineStateLabels[box.top.state]}
            {box.top.descendants > 0 &&
              ` · ${descendantsText(box.top.descendants)}`}
          </p>
          {box.forks && <p className="font-medium">{BEFORE_FORK}</p>}
        </div>
      </foreignObject>
    );
  }
  const from = place.get(box.from)!;
  const lineY = y(from.layer) + BOX_HEIGHT / 2;
  return (
    <>
      <line
        x1={x(from.slot) + BOX_WIDTH}
        y1={lineY}
        x2={left}
        y2={lineY}
        strokeWidth="1.5"
        strokeDasharray="4 3"
        className="stroke-muted-foreground"
        markerEnd="url(#flow-arrow)"
      />
      <foreignObject x={left} y={top} width={BOX_WIDTH} height={BOX_HEIGHT}>
        <div
          data-flow-box="branches"
          className="h-full space-y-1 overflow-hidden rounded-md border border-dashed border-input bg-background p-2 text-xs"
        >
          <p className="font-medium">{OTHER_BRANCHES_TITLE}</p>
          <ul aria-label={OTHER_BRANCHES_TITLE} className="space-y-0.5">
            {box.flows.map((flow) => (
              <li key={flow.id}>
                <Link
                  to={userStorylinePath(flow.id)}
                  className="line-clamp-1 break-words underline"
                >
                  {flow.title}
                </Link>
              </li>
            ))}
            {box.others > 0 && (
              <li className="text-muted-foreground">
                {otherBranches(box.others)}
              </li>
            )}
          </ul>
        </div>
      </foreignObject>
    </>
  );
}
