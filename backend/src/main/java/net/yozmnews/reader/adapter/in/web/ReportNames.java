package net.yozmnews.reader.adapter.in.web;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import net.yozmnews.event.EventId;
import net.yozmnews.platform.UserId;
import net.yozmnews.storyline.StorylineId;
import net.yozmnews.user.UserStorylineSummaryRef;

/**
 * 변화 리포트가 가리키는 스토리라인 · 사건의 표시 이름 맞붙이기 — docs/specs/reader.md §5 reader-R16.
 * <p>
 * 스토리라인(인용 · 숫자 줄의 지금 스토리라인)은 그 스토리라인이 든 정리된 사용자 스토리라인(지금 꼭대기로 푸는 일은
 * {@link net.yozmnews.user.UserStorylineSummaries#summariesOf} 가 한다)의 제목 · ID 를 단다 — 정리가 없으면 화면은 링크 없이 ID 로 적는다
 * (정리되지 않은 흐름은 공용 타임라인이 열리지 않는다 — reader-R69). 스토리라인은 대표 기사로 부르지 않는다. 사건은 대표 기사를 단다. 한 응답에
 * 각 조회를 한 번 부른다(상한으로 나누는 것 밖).
 */
final class ReportNames {

	private final UserStorylineRefs refs;

	private final EventTitles titles;

	ReportNames(UserStorylineRefs refs, EventTitles titles) {
		this.refs = Objects.requireNonNull(refs, "refs");
		this.titles = Objects.requireNonNull(titles, "titles");
	}

	/**
	 * @param storylines 지금 스토리라인 ID 들 — 그새 없어진 스토리라인은 정리가 없는 이름으로 낸다
	 * @param events 사건 ID 들
	 */
	Named of(UserId user, Collection<StorylineId> storylines, Collection<EventId> events) {
		List<StorylineId> distinct = storylines.stream().distinct().toList();
		Map<StorylineId, List<UserStorylineSummaryRef>> summaries = this.refs.of(user, distinct);
		Map<StorylineId, ReportStorylineResponse> named = new LinkedHashMap<>();
		for (StorylineId id : distinct) {
			named.put(id, new ReportStorylineResponse(id.value(),
					summaries.getOrDefault(id, List.of())
						.stream()
						.map(UserStorylineResponses.RefResponse::of)
						.toList()));
		}
		return new Named(named, this.titles.of(events));
	}

	/**
	 * 맞붙인 이름
	 * @param storylines 스토리라인 ID → 그 스토리라인의 표시
	 * @param events 사건 ID → 대표 기사 — 대표가 없거나 기사가 지워진 사건은 빠진다
	 */
	record Named(Map<StorylineId, ReportStorylineResponse> storylines, Map<EventId, NewsArticleResponse> events) {
	}

}
