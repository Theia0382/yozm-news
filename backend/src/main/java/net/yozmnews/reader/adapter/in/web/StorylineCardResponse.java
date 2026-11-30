package net.yozmnews.reader.adapter.in.web;

import java.time.Instant;

import net.yozmnews.storyline.StorylineState;
import net.yozmnews.storyline.StorylineView;

/**
 * 스토리라인 카드 — 상태 · 닫은 사건 집합의 사건 수 · 기사 수 · 첫 · 마지막 기사 시각. docs/specs/reader.md §5 reader-R3. 대표 기사 · 보도 강도 ·
 * 소스 수 · 중요도는 싣지 않는다 — 스토리라인의 이름은 세션 사용자의 정리에서 고른다({@link StorylineNames}).
 */
record StorylineCardResponse(long id, StorylineState state, int eventCount, int articleCount, Instant firstArticleAt,
		Instant lastArticleAt) {

	static StorylineCardResponse of(StorylineView view) {
		return new StorylineCardResponse(view.id().value(), view.state(), view.eventCount(), view.articleCount(),
				view.firstArticleAt(), view.lastArticleAt());
	}

}
