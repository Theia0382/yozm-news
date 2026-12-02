import { Link } from "react-router";
import type {
  DigestDay,
  DigestRequestStatus,
} from "@/features/digests/digestQueries";
import {
  NOT_YET_TODAY,
  NO_USABLE_MODEL_TEXT,
  scheduledTodayText,
} from "@/features/digests/digestTexts";
import { clockIn, zoneLabel } from "@/features/digests/todaySchedule";
import { MODEL_SECTION_ID } from "@/features/interests/interestTexts";
import {
  SETTINGS_KEYS_PATH,
  SETTINGS_PATH,
} from "@/features/settings/settingsTexts";

/**
 * 오늘 다이제스트 안내 — 쓸 모델이 없으면 설정의 LLM 키 탭 · 모델 절로 안내하고, 다이제스트 날짜가 없거나 오늘보다 앞서고 만드는 중이 아니면 서버가
 * 정한 오늘 일정 생성 시각(없으면 아직 없다는 말)을 알린다(ADR-0237 · docs/specs/digest.md digest-R40). 다이제스트 홈과 홈의 오늘 다이제스트
 * 카드가 함께 쓴다.
 */
export function TodayNote({
  status,
  day,
}: {
  status: DigestRequestStatus;
  day: DigestDay | null;
}) {
  if (!status.usableModel) {
    return (
      <p role="note">
        {NO_USABLE_MODEL_TEXT}{" "}
        <Link to={SETTINGS_KEYS_PATH} className="underline">
          LLM 키
        </Link>{" "}
        ·{" "}
        <Link to={`${SETTINGS_PATH}#${MODEL_SECTION_ID}`} className="underline">
          설정
        </Link>
      </p>
    );
  }
  const noToday = day === null || day.date < status.today;
  if (!noToday || status.inProgress) {
    return null;
  }
  const time =
    status.scheduledAt === null
      ? null
      : clockIn(status.scheduledAt, status.timezone);
  return (
    <p role="note">
      {time !== null
        ? scheduledTodayText(time, zoneLabel(status.timezone))
        : NOT_YET_TODAY}
    </p>
  );
}
