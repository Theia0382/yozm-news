import { useIsFetching, useQueryClient } from "@tanstack/react-query";
import { useEffect, useRef } from "react";
import { useLocation } from "react-router";
import { UNREACHABLE_TEXT } from "@/features/account/accountTexts";
import {
  INTERESTS_QUERY_KEY,
  InterestRequestError,
} from "@/features/interests/interestQueries";
import { SESSION_QUERY_KEY } from "@/features/session/sessionQueries";

// 관심 설정 데이터의 절이 함께 쓰는 저장 · 조회 도우미 — 관심 설정 화면과 설정의 다이제스트 탭이 쓴다. 절 부품은 interestSectionParts.

/** 한 절의 안내 — 성공은 알림(status), 실패는 경고(alert)로 읽힌다 */
export type Message = { tone: "status" | "alert"; text: string };

/** 저장 안내는 바깥에 둔다 — 저장 뒤 다시 읽어 폼을 새로 채워도 안내가 남는다 */
export type FormProps<T> = {
  data: T;
  setMessage: (message: Message | null) => void;
};

/** 저장 요청을 보내고 안내를 고른다 — 닿지 못하면 연결 안내 */
export async function attempt(
  setBusy: (busy: boolean) => void,
  setMessage: (message: Message | null) => void,
  action: () => Promise<Message>,
) {
  setBusy(true);
  setMessage(null);
  try {
    setMessage(await action());
  } catch {
    setMessage({ tone: "alert", text: UNREACHABLE_TEXT });
  } finally {
    setBusy(false);
  }
}

/**
 * 관심 설정 조회가 401(세션이 끝남)이면 로그인 상태를 다시 읽는다 — 로그인 화면으로 보낼지는 다시 읽은 로그인 상태로 로그인 틀이 정한다
 * (docs/specs/web.md web-R3).
 * @param errors 화면이 부르는 관심 설정 조회의 오류
 * @return 401 인 조회가 있는가 — 화면은 그때 읽기 실패 안내를 감춘다
 */
export function useRefreshSessionOnUnauthorized(
  ...errors: readonly unknown[]
): boolean {
  const queryClient = useQueryClient();
  const unauthenticated = errors.some(
    (error) => error instanceof InterestRequestError && error.status === 401,
  );
  useEffect(() => {
    if (unauthenticated) {
      void queryClient.invalidateQueries({ queryKey: SESSION_QUERY_KEY });
    }
  }, [unauthenticated, queryClient]);
  return unauthenticated;
}

/**
 * 관심 설정 조회(`INTERESTS_QUERY_KEY` 접두)가 모두 끝난 뒤 한 번, 라우터 위치의 해시가 가리키는 절로 내려간다 — 절 위의 내용이 비동기로
 * 채워져 자리가 바뀌므로 다 읽은 뒤에 내려간다. 브라우저 주소가 아니라 라우터 위치를 읽어 화면 안 이동과 같은 값을 쓴다.
 * @param started 첫 조회가 시작됐다 — 조회가 걸리기 전의 0 을 끝으로 읽지 않게 한다
 */
export function useScrollToHashWhenLoaded(started: boolean) {
  const { hash } = useLocation();
  const fetching = useIsFetching({ queryKey: INTERESTS_QUERY_KEY });
  const scrolled = useRef(false);
  useEffect(() => {
    if (scrolled.current || hash === "" || !started || fetching > 0) {
      return;
    }
    scrolled.current = true;
    document.getElementById(hash.slice(1))?.scrollIntoView();
  }, [hash, started, fetching]);
}
