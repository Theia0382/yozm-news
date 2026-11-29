package net.yozmnews.reader.adapter.in.web;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import net.yozmnews.article.ArticleDirectory;
import net.yozmnews.digest.ReceivedArticles;
import net.yozmnews.event.EventDirectory;
import net.yozmnews.event.EventId;
import net.yozmnews.platform.ApiProblem;
import net.yozmnews.platform.UserId;
import net.yozmnews.platform.WebRole;
import net.yozmnews.storyline.NearTops;
import net.yozmnews.storyline.StorylineDirectory;
import net.yozmnews.storyline.StorylineEvent;
import net.yozmnews.storyline.StorylineId;
import net.yozmnews.storyline.StorylineView;
import net.yozmnews.user.UserStorylineSummaries;
import net.yozmnews.user.UserStorylineSummaryTop;
import net.yozmnews.user.ViewableStorylines;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 독자 화면의 공용 스토리라인 — 꼭대기 하나의 타임라인 · ID 여럿의 카드. docs/specs/reader.md §3 · reader-R3 ~ R7 · R69 ~ R71.
 * <p>
 * {@code storyline} · {@code event} · {@code article} · {@code digest} · {@code user} 의 공개 조회만 부르고 응답 모양을 정한다. 세션 사용자가 볼 수
 * 있는가는 {@code user} 가 정한다 — 타임라인은 {@link UserStorylineSummaries#summariesOf} 가 빈 값이면 없는 스토리라인과 같은 404, 카드는
 * {@link ViewableStorylines#cardable} 에 들지 않으면 뺀다. 타임라인은 늘 꼭대기의 것이다 — 하위 · 합쳐진 ID 로 오면 꼭대기를 낸다. 앞 · 이어진
 * 흐름은 {@code storyline} 이 꼭대기 사이 이어짐을 따라 볼 수 없는 꼭대기를 건너 처음 닿는 볼 수 있는 꼭대기다 — 멈출 꼭대기는
 * {@link UserStorylineSummaries#summarizedMembers} 다. 스토리라인은 대표 기사로 부르지 않는다({@link StorylineNames}). 두 처리기 모두 세션이
 * 필요하고 키 관문 뒤다(키 없이 여는 표시 · 요청 방어 표시가 없다). 트랜잭션을 열지 않는다 — 여러 공개 조회는 한 스냅숏이 아니다.
 */
@WebRole
@RestController
class StorylineScreenController {

	private final StorylineDirectory storylines;

	private final UserStorylineSummaries summaries;

	private final ViewableStorylines viewable;

	private final EventTitles titles;

	private final ReceivedMarks received;

	StorylineScreenController(StorylineDirectory storylines, EventDirectory events, ArticleDirectory articles,
			ReceivedArticles received, UserStorylineSummaries summaries, ViewableStorylines viewable) {
		this.storylines = Objects.requireNonNull(storylines, "storylines");
		this.summaries = Objects.requireNonNull(summaries, "summaries");
		this.viewable = Objects.requireNonNull(viewable, "viewable");
		this.titles = new EventTitles(events, new ScreenArticles(articles));
		this.received = new ReceivedMarks(events, received);
	}

	@GetMapping("/api/storylines/{id}")
	@ApiResponse(responseCode = "200", description = "OK", useReturnTypeSchema = true)
	@ApiResponse(responseCode = "404", description = "없는 스토리라인이거나 세션 사용자가 볼 수 없는 스토리라인이다",
			content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
					schema = @Schema(implementation = ApiProblem.class)))
	StorylineTimelineResponse storylineTimeline(UserId user, @Parameter(
			description = "스토리라인 ID — 합쳐진 스토리라인이면 남는 스토리라인의, 하위면 그 꼭대기의 타임라인을 낸다") @PathVariable long id) {
		NearTops near = this.storylines
			.nearTopsOf(ScreenRequests.storyline(id), this.summaries.summarizedMembers(user))
			.orElseThrow(() -> ScreenRequests.unknownStoryline(id));
		Set<StorylineId> asked = new LinkedHashSet<>();
		asked.add(near.top());
		asked.addAll(sorted(near.previous()));
		asked.addAll(sorted(near.next()));
		Map<StorylineId, List<UserStorylineSummaryTop>> held = summariesOf(user, List.copyOf(asked));
		// 볼 수 없는 스토리라인은 없는 스토리라인과 같은 404 다 — 응답으로 있음 · 없음을 가르지 않는다
		List<UserStorylineSummaryTop> own = held.get(near.top());
		if (own == null) {
			throw ScreenRequests.unknownStoryline(id);
		}
		Map<StorylineId, StorylineView> found = this.storylines.findAll(asked);
		StorylineView view = found.get(near.top());
		if (view == null) {
			throw ScreenRequests.unknownStoryline(id);
		}
		List<StorylineEvent> timeline = this.storylines.events(view.id());
		List<EventId> eventIds = timeline.stream().map(event -> event.event().id()).toList();
		Map<EventId, NewsArticleResponse> titles = this.titles.of(eventIds);
		Map<EventId, LocalDate> marks = this.received.of(user, eventIds);
		List<TimelineEventResponse> events = timeline.stream()
			.map(event -> new TimelineEventResponse(event.event().id().value(), event.direct(),
					event.event().articleCount(), event.event().firstArticleAt(), event.event().lastArticleAt(),
					titles.get(event.event().id()), marks.get(event.event().id())))
			.toList();
		return new StorylineTimelineResponse(StorylineCardResponse.of(view), refs(near.previous(), found, held),
				refs(near.next(), found, held), events, own.stream().map(TimelineSummaryResponse::of).toList());
	}

	@GetMapping("/api/storyline-cards")
	@ApiResponse(responseCode = "200", description = "OK", useReturnTypeSchema = true)
	@ApiResponse(responseCode = "400", description = "ids 가 비었거나 너무 많거나 1 미만 ID 가 있다",
			content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
					schema = @Schema(implementation = ApiProblem.class)))
	StorylineCardsResponse storylineCards(UserId user,
			@Parameter(description = "스토리라인 ID — 쉼표로 이은 1 ~ 100개(같은 ID 포함)") @RequestParam List<Long> ids) {
		List<StorylineId> requested = ScreenRequests.ids(ids);
		// 카드를 볼 수 없는 ID 는 없는 ID 처럼 빠진다
		Set<StorylineId> cardable = this.viewable.cardable(user, requested);
		Map<StorylineId, List<UserStorylineSummaryTop>> held = summariesOf(user, requested);
		Map<StorylineId, StorylineView> found = this.storylines.findAll(
				requested.stream().filter(cardable::contains).toList());
		List<StorylineCardEntryResponse> cards = new ArrayList<>();
		for (StorylineId id : requested) {
			StorylineView view = found.get(id);
			if (view != null) {
				cards.add(new StorylineCardEntryResponse(id.value(), StorylineCardResponse.of(view),
						StorylineNames.of(held.get(id)), held.containsKey(id)));
			}
		}
		return new StorylineCardsResponse(cards);
	}

	/** 스토리라인마다 그것이 든 세션 사용자의 정리 — {@link UserStorylineSummaries#MAX_STORYLINES} 씩 묻는다 */
	private Map<StorylineId, List<UserStorylineSummaryTop>> summariesOf(UserId user, List<StorylineId> storylines) {
		Map<StorylineId, List<UserStorylineSummaryTop>> found = new LinkedHashMap<>();
		for (int from = 0; from < storylines.size(); from += UserStorylineSummaries.MAX_STORYLINES) {
			found.putAll(this.summaries.summariesOf(user,
					storylines.subList(from, Math.min(storylines.size(), from + UserStorylineSummaries.MAX_STORYLINES))));
		}
		return found;
	}

	/**
	 * 앞 · 이어진 흐름 — ID 순. 세션 사용자의 정리가 없는 꼭대기(멈출 꼭대기로 걸은 뒤 그새 정리가 빠짐)와 그새 없어진 꼭대기는 뺀다. 이름은
	 * {@link StorylineNames}
	 */
	private static List<StorylineRefResponse> refs(Collection<StorylineId> tops, Map<StorylineId, StorylineView> found,
			Map<StorylineId, List<UserStorylineSummaryTop>> held) {
		List<StorylineRefResponse> refs = new ArrayList<>();
		for (StorylineId top : sorted(tops)) {
			StorylineView view = found.get(top);
			List<UserStorylineSummaryTop> summaries = held.get(top);
			if (view != null && summaries != null) {
				refs.add(new StorylineRefResponse(top.value(), StorylineNames.of(summaries), view.state()));
			}
		}
		return refs;
	}

	private static List<StorylineId> sorted(Collection<StorylineId> ids) {
		return ids.stream().sorted((a, b) -> Long.compare(a.value(), b.value())).toList();
	}

}
