package net.yozmnews.reader.adapter.in.web;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import net.yozmnews.event.EventId;
import net.yozmnews.platform.UserId;
import net.yozmnews.storyline.StorylineDirectory;
import net.yozmnews.storyline.StorylineId;
import net.yozmnews.storyline.StorylineView;
import net.yozmnews.user.UserStorylineSummaryRef;

/**
 * 변화 리포트가 가리키는 스토리라인 · 사건의 표시 이름 맞붙이기 — docs/specs/reader.md §5 reader-R16.
 * <p>
 * 스토리라인(인용 · 숫자 줄의 지금 스토리라인)은 그 스토리라인이 든 정리된 사용자 스토리라인(지금 꼭대기로 푸는 일은
 * {@link net.yozmnews.user.UserStorylineSummaries#summariesOf} 가 한다)의 제목 · ID 와, 그 스토리라인의 대표 사건 대표 기사를 단다 — 정리가 없으면 화면은 링크 없이 대표 기사 제목만 보인다(정리되지 않은 흐름은 공용 타임라인이
 * 열리지 않는다 — reader-R69). 사건은 대표 기사를 단다. 한 응답에 각 조회를 한 번 부른다(상한으로 나누는 것 밖) — 대표 기사는 스토리라인과 사건을 모아 한 번에 읽는다.
 */
final class ReportNames {

	private final StorylineDirectory storylines;

	private final UserStorylineRefs refs;

	private final StorylineTitles titles;

	ReportNames(StorylineDirectory storylines, UserStorylineRefs refs, StorylineTitles titles) {
		this.storylines = Objects.requireNonNull(storylines, "storylines");
		this.refs = Objects.requireNonNull(refs, "refs");
		this.titles = Objects.requireNonNull(titles, "titles");
	}

	/**
	 * @param storylines 지금 스토리라인 ID 들 — 그새 없어진 스토리라인은 대표 기사 · 정리가 없는 이름으로 낸다
	 * @param events 사건 ID 들
	 */
	Named of(UserId user, Collection<StorylineId> storylines, Collection<EventId> events) {
		List<StorylineId> distinct = storylines.stream().distinct().toList();
		Map<StorylineId, StorylineView> views = distinct.isEmpty() ? Map.of() : this.storylines.findAll(distinct);
		Map<StorylineId, List<UserStorylineSummaryRef>> summaries = this.refs.of(user, distinct);
		Set<EventId> represented = new LinkedHashSet<>(events);
		views.values().forEach(view -> represented.add(view.representativeEvent()));
		Map<EventId, NewsArticleResponse> articles = this.titles.of(represented);

		Map<StorylineId, ReportStorylineResponse> named = new LinkedHashMap<>();
		for (StorylineId id : distinct) {
			StorylineView view = views.get(id);
			named.put(id, new ReportStorylineResponse(id.value(),
					(view == null) ? null : articles.get(view.representativeEvent()),
					summaries.getOrDefault(id, List.of())
						.stream()
						.map(UserStorylineResponses.RefResponse::of)
						.toList()));
		}
		Map<EventId, NewsArticleResponse> eventArticles = new LinkedHashMap<>();
		events.forEach(event -> {
			NewsArticleResponse article = articles.get(event);
			if (article != null) {
				eventArticles.put(event, article);
			}
		});
		return new Named(named, eventArticles);
	}

	/**
	 * 맞붙인 이름
	 * @param storylines 스토리라인 ID → 그 스토리라인의 표시
	 * @param events 사건 ID → 대표 기사 — 대표가 없거나 기사가 지워진 사건은 빠진다
	 */
	record Named(Map<StorylineId, ReportStorylineResponse> storylines, Map<EventId, NewsArticleResponse> events) {
	}

}
