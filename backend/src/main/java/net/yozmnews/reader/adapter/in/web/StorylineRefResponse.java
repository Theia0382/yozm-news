package net.yozmnews.reader.adapter.in.web;

import net.yozmnews.storyline.StorylineState;
import org.jspecify.annotations.Nullable;

/**
 * 관계로 이어진 스토리라인 — ID(합쳐졌으면 남는 쪽) · 대표 기사 제목 · 상태 · 세션 사용자가 그 타임라인을 볼 수 있는가. docs/specs/reader.md §5
 * reader-R4 · R23.
 *
 * @param title 대표 기사 제목 — 없으면 null
 * @param viewable 그 스토리라인의 타임라인을 볼 수 있는가 — 아니면 화면은 링크를 달지 않는다
 */
record StorylineRefResponse(long id, @Nullable String title, StorylineState state, boolean viewable) {
}
