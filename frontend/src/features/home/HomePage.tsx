import type { ReactNode } from "react";
import { Link } from "react-router";
import { AttemptNotice } from "@/features/digests/DigestDayView";
import {
  type ShownDigest,
  hasNoContent,
  overviewOf,
  useDigestHome,
} from "@/features/digests/digestQueries";
import {
  DIGEST_HOME_PATH,
  DIGEST_HOME_TITLE,
  LOAD_FAILED as DIGEST_LOAD_FAILED,
  NO_CONTENT_TEXT,
  NO_DIGEST_YET,
} from "@/features/digests/digestTexts";
import { TodayNote } from "@/features/digests/TodayNote";
import { TopicSuggestionCard } from "@/features/digests/TopicSuggestionCard";
import {
  DIGEST_HOME_LINK,
  HOME_STORYLINE_COUNT,
  HOME_TITLE,
  REPORTS_LINK,
  STORYLINES_LINK,
  noReportOfKind,
} from "@/features/home/homeTexts";
import { useInterestTags } from "@/features/interests/interestQueries";
import {
  INTERESTS_PATH,
  NO_TOPIC_TEXT,
} from "@/features/interests/interestTexts";
import { type ReportKind, useReports } from "@/features/reports/reportQueries";
import {
  LIST_LOAD_FAILED,
  NO_REPORTS,
  REPORTS_PATH,
  REPORTS_TITLE,
  kindLabels,
  reportKinds,
  reportPath,
  reportTitle,
  statusLabels,
} from "@/features/reports/reportTexts";
import {
  LOAD_FAILED as STORYLINES_LOAD_FAILED,
  NO_USER_STORYLINES,
  STORYLINES_PATH,
  STORYLINES_TITLE,
  summarizedAt,
  summaryHeadings,
  userStorylinePath,
} from "@/features/storylines/storylineTexts";
import { useUserStorylines } from "@/features/storylines/userStorylineQueries";
import { NARROW_WIDTH, PAGE_FRAME } from "@/shared/ui/widths";

/**
 * 홈 — 로그인 뒤 첫 화면. 구독 주제 안내 · 구독 제안, 오늘 다이제스트, 변화 리포트, 사건 흐름 카드를 모으고 카드마다 그 화면으로 잇는다
 * (docs/specs/web.md web-R32). 카드마다 다른 기능 폴더의 조회를 따로 불러 한 카드를 읽지 못해도 다른 카드는 그린다. 내용이 없는 카드는
 * 무엇을 하면 생기는지 안내한다.
 */
export function HomePage() {
  return (
    <section className={`${PAGE_FRAME} ${NARROW_WIDTH} space-y-6`}>
      <h1 className="text-3xl font-bold tracking-tight">{HOME_TITLE}</h1>
      <NoTopicNote />
      <TopicSuggestionCard />
      <TodayDigestCard />
      <ReportsCard />
      <UserStorylinesCard />
    </section>
  );
}

/** 구독한 주제가 없으면 관심 설정으로 안내한다(docs/specs/user.md user-R43) */
function NoTopicNote() {
  const tags = useInterestTags();
  if (tags.data === undefined || tags.data.preferences.topics.length > 0) {
    return null;
  }
  return (
    <p role="note">
      {NO_TOPIC_TEXT}{" "}
      <Link to={INTERESTS_PATH} className="underline">
        관심 설정으로 가기
      </Link>
    </p>
  );
}

/** 카드 껍데기 — 제목을 카드의 접근 이름으로 달고, 맨 아래에 그 화면 전체로 가는 링크를 둔다 */
function HomeCard({
  id,
  title,
  more,
  children,
}: {
  id: string;
  title: string;
  more: { to: string; label: string };
  children: ReactNode;
}) {
  return (
    <article
      aria-labelledby={id}
      className="space-y-3 rounded-md border border-input p-4"
    >
      <h2 id={id} className="text-xl font-semibold">
        {title}
      </h2>
      {children}
      <p className="text-sm">
        <Link to={more.to} className="underline">
          {more.label}
        </Link>
      </p>
    </article>
  );
}

/**
 * 오늘 다이제스트 — 오늘 안내, 가장 최근 시도의 알림, 보이는 다이제스트의 개요 전문을 다이제스트 홈과 같은 순서로 그린다. 날짜는 적지 않는다 —
 * 보이는 날짜가 오늘보다 앞서면 오늘 안내가 오늘 다이제스트를 언제 만드는지 알린다. 날짜의 상태를 하나로 접지 않고 다이제스트 화면과 같은 부품으로
 * 그린다(보이는 다이제스트 유무 · 가장 최근 시도)
 */
function TodayDigestCard() {
  const home = useDigestHome();
  return (
    <HomeCard
      id="home-digest"
      title={DIGEST_HOME_TITLE}
      more={{ to: DIGEST_HOME_PATH, label: DIGEST_HOME_LINK }}
    >
      {home.isPending && <p className="text-muted-foreground">불러오는 중…</p>}
      {home.isError && <p role="alert">{DIGEST_LOAD_FAILED}</p>}
      {home.data && (
        <div className="space-y-2">
          {home.data.status && (
            <TodayNote status={home.data.status} day={home.data.day} />
          )}
          {home.data.day ? (
            <>
              <AttemptNotice
                shown={home.data.day.shown}
                latest={home.data.day.latest}
              />
              {home.data.day.shown && (
                <DigestOverview shown={home.data.day.shown} />
              )}
            </>
          ) : (
            <p>{NO_DIGEST_YET}</p>
          )}
        </div>
      )}
    </HomeCard>
  );
}

/** 보이는 다이제스트의 개요 전문 — 다이제스트 화면과 같이 글자로만 그린다. 섹션이 비었으면 다이제스트 화면과 같은 안내 */
function DigestOverview({ shown }: { shown: ShownDigest }) {
  if (hasNoContent(shown)) {
    return <p role="note">{NO_CONTENT_TEXT}</p>;
  }
  const overview = overviewOf(shown);
  return overview === null ? null : (
    <p className="break-words whitespace-pre-line">{overview}</p>
  );
}

/** 변화 리포트 — 종류마다 가장 최근 한 편. 두 종류가 모두 비었으면 어떻게 생기는지 안내한다 */
function ReportsCard() {
  // 훅은 반복문에서 부르지 않는다 — 종류가 늘면 satisfies 가 컴파일 오류로 알린다
  const queries = {
    WEEK: useReports("WEEK"),
    MONTH: useReports("MONTH"),
  } satisfies Record<ReportKind, ReportsQuery>;
  const lists = reportKinds.map((kind) => ({ kind, query: queries[kind] }));
  const bothEmpty = lists.every(
    ({ query }) => query.data !== undefined && latestOf(query.data) === null,
  );
  return (
    <HomeCard
      id="home-reports"
      title={REPORTS_TITLE}
      more={{ to: REPORTS_PATH, label: REPORTS_LINK }}
    >
      {bothEmpty ? (
        <p>{NO_REPORTS}</p>
      ) : (
        <ul className="space-y-1">
          {lists.map(({ kind, query }) => (
            <li key={kind}>
              <LatestReport kind={kind} query={query} />
            </li>
          ))}
        </ul>
      )}
    </HomeCard>
  );
}

type ReportsQuery = ReturnType<typeof useReports>;

/** 첫 쪽의 첫 줄 — 목록은 최근 순이다(docs/specs/reader.md reader-R58) */
function latestOf(data: NonNullable<ReportsQuery["data"]>) {
  return data.pages[0]?.reports[0] ?? null;
}

function LatestReport({
  kind,
  query,
}: {
  kind: ReportKind;
  query: ReportsQuery;
}) {
  if (query.isPending) {
    return <p className="text-muted-foreground">불러오는 중…</p>;
  }
  if (query.isError) {
    return <p role="alert">{LIST_LOAD_FAILED}</p>;
  }
  const report = latestOf(query.data);
  if (report === null) {
    return <p>{noReportOfKind(kindLabels[kind])}</p>;
  }
  const status = statusLabels[report.status];
  return (
    <p>
      <Link to={reportPath(report.id)} className="underline">
        {reportTitle(report.kind, report.firstDay, report.lastDay)}
      </Link>
      {status !== null && (
        <span className="text-sm text-muted-foreground"> · {status}</span>
      )}
    </p>
  );
}

/** 사건 흐름 — 마지막으로 정리한 순의 앞 몇 개. 없으면 어떻게 생기는지 안내한다 */
function UserStorylinesCard() {
  const list = useUserStorylines();
  const cards = list.data?.slice(0, HOME_STORYLINE_COUNT) ?? [];
  return (
    <HomeCard
      id="home-storylines"
      title={STORYLINES_TITLE}
      more={{ to: STORYLINES_PATH, label: STORYLINES_LINK }}
    >
      {list.isPending && <p className="text-muted-foreground">불러오는 중…</p>}
      {list.isError && <p role="alert">{STORYLINES_LOAD_FAILED}</p>}
      {list.data && cards.length === 0 && <p>{NO_USER_STORYLINES}</p>}
      {cards.length > 0 && (
        <ul className="space-y-3">
          {cards.map((card) => (
            <li key={card.id} className="space-y-1">
              <p className="font-medium break-words">
                <Link to={userStorylinePath(card.id)} className="underline">
                  {card.title}
                </Link>
              </p>
              <p className="text-sm break-words">
                <span className="font-medium">{summaryHeadings.recent}</span>{" "}
                {card.recent}
              </p>
              <p className="text-sm text-muted-foreground tabular-nums">
                {summarizedAt(card.updatedAt)}
              </p>
            </li>
          ))}
        </ul>
      )}
    </HomeCard>
  );
}
