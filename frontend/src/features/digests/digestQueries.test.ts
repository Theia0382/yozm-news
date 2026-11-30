import { describe, expect, it } from "vitest";
import {
  DigestRequestError,
  hasNoContent,
  isOverview,
  overviewOf,
  retryUnlessKeyRequired,
} from "@/features/digests/digestQueries";
import { SECTIONS, shown } from "@/features/digests/digestTestKit";
import { TopicSuggestionRequestError } from "@/features/digests/topicSuggestionQueries";

describe("retryUnlessKeyRequired", () => {
  it("키 관문의 403 은 다시 묻지 않는다", () => {
    expect(retryUnlessKeyRequired(0, new DigestRequestError(403))).toBe(false);
    expect(
      retryUnlessKeyRequired(0, new TopicSuggestionRequestError(403)),
    ).toBe(false);
  });

  it("그 밖의 실패는 세 번까지 다시 묻는다", () => {
    expect(
      retryUnlessKeyRequired(2, new TopicSuggestionRequestError(500)),
    ).toBe(true);
    expect(
      retryUnlessKeyRequired(3, new TopicSuggestionRequestError(500)),
    ).toBe(false);
    expect(retryUnlessKeyRequired(0, new TypeError("Failed to fetch"))).toBe(
      true,
    );
  });
});

describe("개요 · 내용 없음 판별", () => {
  it("개요 섹션만 개요다", () => {
    expect(SECTIONS.map(isOverview)).toEqual([true, false, false]);
  });

  it("개요 섹션의 본문을 낸다", () => {
    expect(overviewOf(shown())).toBe("오늘의 흐름 <b>굵게</b>");
  });

  it("개요 섹션이 없으면 개요가 없다", () => {
    expect(overviewOf(shown({ sections: SECTIONS.slice(1) }))).toBeNull();
    expect(overviewOf(shown({ sections: [] }))).toBeNull();
  });

  it("섹션이 비면 보일 내용이 없다", () => {
    expect(hasNoContent(shown({ sections: [] }))).toBe(true);
    expect(hasNoContent(shown({ sections: SECTIONS.slice(1) }))).toBe(false);
  });
});
