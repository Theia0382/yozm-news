package net.yozmnews.reader.adapter.in.web;

import net.yozmnews.storyline.StorylineState;
import org.jspecify.annotations.Nullable;

/**
 * 타임라인의 앞 · 이어진 흐름 하나 — 세션 사용자가 볼 수 있는 꼭대기의 ID · 이름 · 상태. docs/specs/reader.md §5 reader-R23. 볼 수 없는 꼭대기는
 * 싣지 않는다 — 그 너머의 볼 수 있는 꼭대기를 잇는다.
 *
 * @param title 그 꼭대기의 이름({@link StorylineNames}) — 꼭대기 글이 없으면 null(화면은 ID 로 적는다)
 */
record StorylineRefResponse(long id, @Nullable String title, StorylineState state) {
}
