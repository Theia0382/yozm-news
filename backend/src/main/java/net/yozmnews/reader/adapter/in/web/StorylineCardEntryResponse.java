package net.yozmnews.reader.adapter.in.web;

import org.jspecify.annotations.Nullable;

/**
 * 받은 ID 하나의 카드 — docs/specs/reader.md §5 reader-R6 · R26 · R71.
 *
 * @param requestedId 받은 스토리라인 ID
 * @param storyline 그 ID 가 가리키는 스토리라인의 카드 — 합쳐졌으면 남는 스토리라인이라 ID 가 다르다
 * @param title 그 스토리라인의 이름({@link StorylineNames}) — 볼 수 없거나 꼭대기 글이 없으면 null(화면은 ID 로 적는다)
 * @param viewable 그 스토리라인의 타임라인을 볼 수 있는가 — 아니면 화면은 링크를 달지 않는다
 */
record StorylineCardEntryResponse(long requestedId, StorylineCardResponse storyline, @Nullable String title,
		boolean viewable) {
}
