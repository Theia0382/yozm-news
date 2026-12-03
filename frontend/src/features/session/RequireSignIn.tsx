import { Link, Navigate, Outlet, useLocation } from "react-router";
import {
  DIGEST_DATES_TITLE,
  DIGEST_HOME_PATH,
  DIGEST_HOME_TITLE,
  DIGESTS_PATH,
} from "@/features/digests/digestTexts";
import { HOME_PATH, HOME_TITLE } from "@/features/home/homeTexts";
import {
  INTEREST_HISTORY_PATH,
  INTEREST_HISTORY_TITLE,
} from "@/features/interestHistory/interestHistoryTexts";
import { INTERESTS_PATH } from "@/features/interests/interestTexts";
import { NoticesLink } from "@/features/notices/NoticesLink";
import { REPORTS_PATH, REPORTS_TITLE } from "@/features/reports/reportTexts";
import { withNext } from "@/features/session/safeNext";
import { useMe } from "@/features/session/sessionQueries";
import { useSignOut } from "@/features/session/useSignOut";
import {
  SETTINGS_ACCOUNT_PATH,
  SETTINGS_KEYS_PATH,
  SETTINGS_PATH,
  SETTINGS_TITLE,
} from "@/features/settings/settingsTexts";
import {
  STORYLINES_PATH,
  STORYLINES_TITLE,
} from "@/features/storylines/storylineTexts";
import { NARROW_WIDTH, PAGE_FRAME } from "@/shared/ui/widths";

/** 첫 로그인의 비밀번호 변경 화면 */
export const PASSWORD_PATH = "/password";

/**
 * LLM 키가 없어도 가는 화면 — 서버가 키 없이도 여는 처리기(키 · 계정 · 알림 · 관심 설정)를 쓰는 화면이다. 설정의 세 탭이 그 처리기를 쓴다.
 * 비밀번호 변경 화면도 계정 처리기를 쓴다 — 첫 로그인의 변경을 마친 뒤 다시 읽은 로그인 상태로 그 화면이 한 번 더 그려져도 LLM 키 탭으로
 * 보내지 않아야 돌아갈 곳(next)으로 간다
 */
const OPEN_WITHOUT_KEY: readonly string[] = [
  SETTINGS_PATH,
  SETTINGS_KEYS_PATH,
  SETTINGS_ACCOUNT_PATH,
  PASSWORD_PATH,
  "/notices",
  INTERESTS_PATH,
];

/**
 * 로그인한 사용자만 보는 화면의 틀 — 로그인하지 않았으면 로그인 화면으로 보내고(돌아올 주소를 next 로), 로그인했으면 머리줄에 알림 · 홈 ·
 * 오늘 다이제스트 · 지난 다이제스트 · 사건 흐름 · 관심사 히스토리 · 변화 리포트 · 관심 설정 · 설정 링크(운영자면 운영자 화면 링크도) · 이름 ·
 * 로그아웃을 둔다. 첫 로그인의 비밀번호 변경이 남았으면 어느 주소든 비밀번호 변경 화면으로 보내고, 머리줄에는 이름 · 로그아웃만
 * 둔다 — 알림 · 설정은 그 상태에서 서버가 거부하는 경로다
 * (docs/specs/account.md §4). 그 다음으로, LLM 키가 없으면 설정(세 탭) · 비밀번호 변경 · 알림 · 관심 설정 화면 밖의 주소를 설정의
 * LLM 키 탭으로 보낸다 — 그 밖의 화면이 쓰는 경로는 키가 없으면 서버가 거부한다.
 */
export function RequireSignIn() {
  const me = useMe();
  const location = useLocation();
  const { signOut, failed: signOutFailed } = useSignOut();

  // 첫 화면 묶음에 들어가므로 cn · 공용 버튼을 들이지 않는다 — 로그인 전에도 모든 방문자가 받는 묶음이다
  if (me.isPending) {
    return (
      <p className={`${PAGE_FRAME} ${NARROW_WIDTH} text-muted-foreground`}>
        로그인 상태를 확인하는 중…
      </p>
    );
  }
  if (me.isError) {
    return (
      <section className={`${PAGE_FRAME} ${NARROW_WIDTH} space-y-3`}>
        <p role="alert">로그인 상태를 확인하지 못했습니다.</p>
        <button
          type="button"
          className="rounded-md border px-3 py-1"
          onClick={() => me.refetch()}
        >
          다시 시도
        </button>
      </section>
    );
  }
  if (me.data.result === "ANONYMOUS") {
    return <Navigate to={withNext("/login", location)} replace />;
  }
  const mustChange = me.data.passwordChangeRequired;
  if (mustChange && location.pathname !== PASSWORD_PATH) {
    return <Navigate to={PASSWORD_PATH} replace />;
  }
  if (
    !mustChange &&
    me.data.llmKeyRequired &&
    !OPEN_WITHOUT_KEY.includes(location.pathname)
  ) {
    return <Navigate to={SETTINGS_KEYS_PATH} replace />;
  }

  return (
    <>
      <header
        className={`${PAGE_FRAME} ${NARROW_WIDTH} flex flex-wrap items-center justify-end gap-x-3 gap-y-1 pb-6 text-sm *:whitespace-nowrap`}
      >
        {!mustChange && (
          <>
            <NoticesLink />
            <Link to={HOME_PATH} className="underline">
              {HOME_TITLE}
            </Link>
            <Link to={DIGEST_HOME_PATH} className="underline">
              {DIGEST_HOME_TITLE}
            </Link>
            <Link to={DIGESTS_PATH} className="underline">
              {DIGEST_DATES_TITLE}
            </Link>
            <Link to={STORYLINES_PATH} className="underline">
              {STORYLINES_TITLE}
            </Link>
            <Link to={INTEREST_HISTORY_PATH} className="underline">
              {INTEREST_HISTORY_TITLE}
            </Link>
            <Link to={REPORTS_PATH} className="underline">
              {REPORTS_TITLE}
            </Link>
            <Link to={INTERESTS_PATH} className="underline">
              관심 설정
            </Link>
            <Link to={SETTINGS_PATH} className="underline">
              {SETTINGS_TITLE}
            </Link>
            {me.data.role === "ADMIN" && (
              <Link to="/admin" className="underline">
                운영자
              </Link>
            )}
          </>
        )}
        <span className="text-muted-foreground">
          {me.data.displayName ?? me.data.email}
        </span>
        <button type="button" className="underline" onClick={signOut}>
          로그아웃
        </button>
      </header>
      {signOutFailed && (
        <p role="alert" className={`${PAGE_FRAME} ${NARROW_WIDTH} pb-6`}>
          로그아웃하지 못했습니다. 다시 시도해 주세요.
        </p>
      )}
      <Outlet />
    </>
  );
}
