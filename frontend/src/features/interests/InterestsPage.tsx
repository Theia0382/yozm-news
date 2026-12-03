import { useQueryClient } from "@tanstack/react-query";
import { type FormEvent, useState } from "react";
import { Link } from "react-router";
import { requestFailedText } from "@/features/account/accountTexts";
import {
  INTEREST_SETTINGS_QUERY_KEY,
  INTEREST_SOURCES_QUERY_KEY,
  INTEREST_TAGS_QUERY_KEY,
  type InterestSettings,
  type InterestSources,
  type InterestTags,
  useInterestSettings,
  useInterestSources,
  useInterestTags,
} from "@/features/interests/interestQueries";
import {
  attempt,
  type FormProps,
  type Message,
  useRefreshSessionOnUnauthorized,
} from "@/features/interests/interestSectionHelpers";
import { Notice, Section } from "@/features/interests/interestSectionParts";
import {
  MONTHLY_DAY_HELP_TEXT,
  MONTHLY_NEEDS_WEEKLY_TEXT,
  monthlyDayName,
  NO_TOPIC_TEXT,
  reportScheduleHelpText,
  type Weekday,
  weekdayNames,
} from "@/features/interests/interestTexts";
import { PRIVACY_PATH } from "@/features/privacy/privacyTexts";
import { useReportConditions } from "@/features/reports/reportQueries";
import {
  INTERESTS_LINK as REPORTS_INTERESTS_LINK,
  REPORTS_PATH,
} from "@/features/reports/reportTexts";
import { useApiClient } from "@/shared/api/client";
import { Button } from "@/shared/ui/button";
import { Checkbox } from "@/shared/ui/checkbox";
import { NARROW_WIDTH, PAGE_FRAME } from "@/shared/ui/widths";

/**
 * 관심 설정 — 주제 구독 · 지역 · 형식 제외, 제외 소스, 일정 · 변화 리포트. 절마다 저장한다. 키가 없어도 쓴다(docs/specs/account.md §3 ·
 * account-R5). 다이제스트 분량 · 모델은 설정의 다이제스트 탭에 있다.
 */
export function InterestsPage() {
  const tags = useInterestTags();
  const unauthenticated = useRefreshSessionOnUnauthorized(tags.error);

  return (
    <section className={`${PAGE_FRAME} ${NARROW_WIDTH} space-y-8`}>
      <h1 className="text-2xl font-bold">관심 설정</h1>
      <p className="text-sm text-muted-foreground">
        다이제스트에 넣을 기사와 만드는 때를 정합니다. 절마다 저장합니다.
      </p>
      {tags.isPending && <p className="text-muted-foreground">읽는 중…</p>}
      {tags.isError && !unauthenticated && (
        <div className="space-y-3">
          <p role="alert">관심 설정을 읽지 못했습니다.</p>
          <Button variant="outline" onClick={() => tags.refetch()}>
            다시 시도
          </Button>
        </div>
      )}
      {tags.data && <TagSection data={tags.data} />}
      <SourcesSection />
      <ScheduleSection />
      <p className="text-sm">
        <Link to={PRIVACY_PATH} className="underline">
          저장하는 것과 LLM 공급자에게 보내는 것
        </Link>
      </p>
    </section>
  );
}

/** 서버 값이 바뀌면 절의 입력을 서버 값으로 다시 채운다 */
function tagsKey(data: InterestTags): string {
  return JSON.stringify([data.tagSet.id, data.preferences]);
}

function CheckField({
  label,
  checked,
  disabled,
  onChange,
}: {
  label: string;
  checked: boolean;
  disabled?: boolean;
  onChange: (checked: boolean) => void;
}) {
  return (
    <label className="flex items-center gap-2 text-sm">
      <Checkbox
        aria-label={label}
        checked={checked}
        disabled={disabled}
        onCheckedChange={(next) => onChange(next === true)}
      />
      {label}
    </label>
  );
}

function TagSection({ data }: { data: InterestTags }) {
  const [message, setMessage] = useState<Message | null>(null);
  return (
    <div className="space-y-3">
      <TagForm key={tagsKey(data)} data={data} setMessage={setMessage} />
      <Notice message={message} />
    </div>
  );
}

function TagForm({ data, setMessage }: FormProps<InterestTags>) {
  const client = useApiClient();
  const queryClient = useQueryClient();
  const [topics, setTopics] = useState(() => new Set(data.preferences.topics));
  const [regions, setRegions] = useState(
    () => new Set(data.preferences.excludedRegions),
  );
  const [formats, setFormats] = useState(
    () => new Set(data.preferences.excludedFormats),
  );
  const [busy, setBusy] = useState(false);

  function toggle(set: Set<string>, key: string, on: boolean): Set<string> {
    const next = new Set(set);
    if (on) {
      next.add(key);
    } else {
      next.delete(key);
    }
    return next;
  }

  function save(event: FormEvent) {
    event.preventDefault();
    void attempt(setBusy, setMessage, async () => {
      const { data: saved, response } = await client.PUT(
        "/api/interests/tags",
        {
          body: {
            tagSetId: data.tagSet.id,
            topics: [...topics],
            excludedRegions: [...regions],
            excludedFormats: [...formats],
          },
        },
      );
      if (!response.ok || !saved) {
        return { tone: "alert", text: requestFailedText(response.status) };
      }
      switch (saved.result) {
        case "SAVED":
          await queryClient.invalidateQueries({
            queryKey: INTEREST_TAGS_QUERY_KEY,
          });
          return { tone: "status", text: "주제 · 지역 · 형식을 저장했습니다." };
        case "TAG_SET_CHANGED":
          await queryClient.invalidateQueries({
            queryKey: INTEREST_TAGS_QUERY_KEY,
          });
          return {
            tone: "alert",
            text: "그사이 태그 체계가 바뀌었습니다. 새 체계로 다시 읽었으니 확인하고 다시 저장해 주세요.",
          };
      }
      const unknown: never = saved.result;
      return {
        tone: "alert",
        text: `알 수 없는 결과입니다: ${String(unknown)}`,
      };
    });
  }

  return (
    <form onSubmit={save} className="space-y-8">
      <Section id="interest-topics" title="구독할 주제">
        <p className="text-sm text-muted-foreground">
          분야를 고르면 그 아래 주제 전부를 구독합니다.
        </p>
        {data.preferences.topics.length === 0 && (
          <p role="note">{NO_TOPIC_TEXT}</p>
        )}
        {data.tagSet.topics.map((category) => {
          const whole = topics.has(category.key);
          return (
            <fieldset key={category.key} className="space-y-1">
              <legend className="sr-only">{category.name}</legend>
              <CheckField
                label={category.name}
                checked={whole}
                onChange={(on) => setTopics(toggle(topics, category.key, on))}
              />
              <div className="grid grid-cols-2 gap-1 pl-6">
                {category.subtopics.map((subtopic) => (
                  <CheckField
                    key={subtopic.key}
                    label={subtopic.name}
                    checked={whole || topics.has(subtopic.key)}
                    disabled={whole}
                    onChange={(on) =>
                      setTopics(toggle(topics, subtopic.key, on))
                    }
                  />
                ))}
              </div>
            </fieldset>
          );
        })}
      </Section>
      <Section id="interest-regions" title="뺄 지역">
        <div className="grid grid-cols-2 gap-1">
          {data.tagSet.regions.map((region) => (
            <CheckField
              key={region.key}
              label={region.name}
              checked={regions.has(region.key)}
              onChange={(on) => setRegions(toggle(regions, region.key, on))}
            />
          ))}
        </div>
      </Section>
      <Section id="interest-formats" title="뺄 형식">
        <div className="grid grid-cols-2 gap-1">
          {data.tagSet.formats.map((format) => (
            <CheckField
              key={format.key}
              label={format.name}
              checked={formats.has(format.key)}
              onChange={(on) => setFormats(toggle(formats, format.key, on))}
            />
          ))}
        </div>
      </Section>
      <Button type="submit" disabled={busy}>
        주제 · 지역 · 형식 저장
      </Button>
    </form>
  );
}

function SourcesSection() {
  const sources = useInterestSources();
  const [message, setMessage] = useState<Message | null>(null);
  return (
    <Section id="interest-sources" title="뺄 소스">
      {sources.isPending && <p className="text-muted-foreground">읽는 중…</p>}
      {sources.isError && <p role="alert">소스를 읽지 못했습니다.</p>}
      {sources.data && (
        <SourcesForm
          key={JSON.stringify(sources.data.excluded)}
          data={sources.data}
          setMessage={setMessage}
        />
      )}
      <Notice message={message} />
    </Section>
  );
}

function SourcesForm({ data, setMessage }: FormProps<InterestSources>) {
  const client = useApiClient();
  const queryClient = useQueryClient();
  const [excluded, setExcluded] = useState(() => new Set(data.excluded));
  const [busy, setBusy] = useState(false);

  function save(event: FormEvent) {
    event.preventDefault();
    void attempt(setBusy, setMessage, async () => {
      const { data: saved, response } = await client.PUT(
        "/api/interests/sources",
        { body: { excluded: [...excluded] } },
      );
      if (!response.ok || !saved) {
        return { tone: "alert", text: requestFailedText(response.status) };
      }
      await queryClient.invalidateQueries({
        queryKey: INTEREST_SOURCES_QUERY_KEY,
      });
      return { tone: "status", text: "뺄 소스를 저장했습니다." };
    });
  }

  if (data.sources.length === 0) {
    return (
      <p className="text-sm text-muted-foreground">고를 소스가 없습니다.</p>
    );
  }
  return (
    <form onSubmit={save} className="space-y-3">
      <div className="grid grid-cols-2 gap-1">
        {data.sources.map((source) => (
          <CheckField
            key={source.id}
            label={source.name ?? `이름 없는 소스 #${source.id}`}
            checked={excluded.has(source.id)}
            onChange={(on) => {
              const next = new Set(excluded);
              if (on) {
                next.add(source.id);
              } else {
                next.delete(source.id);
              }
              setExcluded(next);
            }}
          />
        ))}
      </div>
      <Button type="submit" disabled={busy}>
        뺄 소스 저장
      </Button>
    </form>
  );
}

function ScheduleSection() {
  const settings = useInterestSettings();
  const [message, setMessage] = useState<Message | null>(null);
  return (
    <Section id="interest-schedule" title="일정 · 변화 리포트">
      <p className="text-sm">
        <Link to={REPORTS_PATH} className="underline">
          {REPORTS_INTERESTS_LINK}
        </Link>
      </p>
      {settings.isPending && <p className="text-muted-foreground">읽는 중…</p>}
      {settings.isError && <p role="alert">설정을 읽지 못했습니다.</p>}
      {settings.data && (
        <ScheduleForm
          key={JSON.stringify(settings.data)}
          data={settings.data}
          setMessage={setMessage}
        />
      )}
      <Notice message={message} />
    </Section>
  );
}

const WEEKDAYS = Object.keys(weekdayNames) as Weekday[];

function ScheduleForm({ data, setMessage }: FormProps<InterestSettings>) {
  const client = useApiClient();
  const conditions = useReportConditions();
  const queryClient = useQueryClient();
  const [timezone, setTimezone] = useState(data.timezone);
  const [digestTime, setDigestTime] = useState(data.digestTime);
  const [weeklyReport, setWeeklyReport] = useState(data.weeklyReport);
  const [weeklyReportDay, setWeeklyReportDay] = useState(data.weeklyReportDay);
  const [monthlyReport, setMonthlyReport] = useState(data.monthlyReport);
  const [monthlyReportDay, setMonthlyReportDay] = useState(
    data.monthlyReportDay,
  );
  const [busy, setBusy] = useState(false);
  const monthlyDays = Array.from(
    {
      length:
        data.monthlyReportDayRange.max - data.monthlyReportDayRange.min + 1,
    },
    (_, index) => data.monthlyReportDayRange.min + index,
  );

  function save(event: FormEvent) {
    event.preventDefault();
    void attempt(setBusy, setMessage, async () => {
      const { data: saved, response } = await client.PUT(
        "/api/interests/settings",
        {
          body: {
            timezone,
            digestTime,
            weeklyReport,
            weeklyReportDay,
            monthlyReport,
            monthlyReportDay,
          },
        },
      );
      if (!response.ok || !saved) {
        return { tone: "alert", text: requestFailedText(response.status) };
      }
      switch (saved.result) {
        case "SAVED":
          await queryClient.invalidateQueries({
            queryKey: INTEREST_SETTINGS_QUERY_KEY,
          });
          return {
            tone: "status",
            text: "일정 · 리포트를 저장했습니다.",
          };
        case "UNKNOWN_TIMEZONE":
          return {
            tone: "alert",
            text: "모르는 시간대입니다. Asia/Seoul 같은 시간대 이름을 적어 주세요.",
          };
      }
      const unknown: never = saved.result;
      return {
        tone: "alert",
        text: `알 수 없는 결과입니다: ${String(unknown)}`,
      };
    });
  }

  return (
    <form onSubmit={save} className="max-w-sm space-y-3">
      <label className="block space-y-1">
        <span className="text-sm">시간대</span>
        <input
          name="timezone"
          required
          value={timezone}
          onChange={(event) => setTimezone(event.target.value)}
          className="w-full rounded-md border border-input bg-background px-2 py-1"
        />
      </label>
      <label className="block space-y-1">
        <span className="text-sm">다이제스트를 만드는 시각</span>
        <input
          type="time"
          name="digestTime"
          required
          step={60}
          value={digestTime}
          onChange={(event) => setDigestTime(event.target.value)}
          className="w-full rounded-md border border-input bg-background px-2 py-1"
        />
      </label>
      <CheckField
        label="주간 변화 리포트 받기"
        checked={weeklyReport}
        onChange={setWeeklyReport}
      />
      <label className="block space-y-1">
        <span className="text-sm">주간 리포트 요일</span>
        <select
          name="weeklyReportDay"
          value={weeklyReportDay}
          disabled={!weeklyReport}
          onChange={(event) =>
            setWeeklyReportDay(event.target.value as Weekday)
          }
          className="w-full rounded-md border border-input bg-background px-2 py-1"
        >
          {WEEKDAYS.map((day) => (
            <option key={day} value={day}>
              {weekdayNames[day]}
            </option>
          ))}
        </select>
      </label>
      <CheckField
        label="월간 변화 리포트 받기"
        checked={monthlyReport}
        disabled={!weeklyReport}
        onChange={setMonthlyReport}
      />
      {!weeklyReport && (
        <p className="text-sm text-muted-foreground">
          {MONTHLY_NEEDS_WEEKLY_TEXT}
        </p>
      )}
      <label className="block space-y-1">
        <span className="text-sm">월간 리포트 날짜</span>
        <select
          name="monthlyReportDay"
          value={monthlyReportDay}
          disabled={!weeklyReport || !monthlyReport}
          onChange={(event) => setMonthlyReportDay(Number(event.target.value))}
          className="w-full rounded-md border border-input bg-background px-2 py-1"
        >
          {monthlyDays.map((day) => (
            <option key={day} value={day}>
              {monthlyDayName(day)}
            </option>
          ))}
        </select>
      </label>
      <p className="text-sm text-muted-foreground">{MONTHLY_DAY_HELP_TEXT}</p>
      <p className="text-sm text-muted-foreground">
        {reportScheduleHelpText(conditions.data)}
      </p>
      <Button type="submit" disabled={busy}>
        일정 · 리포트 저장
      </Button>
    </form>
  );
}
