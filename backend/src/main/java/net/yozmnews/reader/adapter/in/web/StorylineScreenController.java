package net.yozmnews.reader.adapter.in.web;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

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
import net.yozmnews.storyline.StorylineDirectory;
import net.yozmnews.storyline.StorylineEvent;
import net.yozmnews.storyline.StorylineId;
import net.yozmnews.storyline.StorylineRelationView;
import net.yozmnews.storyline.StorylineView;
import net.yozmnews.user.UserStorylineSummaries;
import net.yozmnews.user.UserStorylineSummaryTop;
import net.yozmnews.user.ViewableStorylines;
import org.jspecify.annotations.Nullable;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 독자 화면의 공용 스토리라인 — 스토리라인 하나의 타임라인 · ID 여럿의 카드. docs/specs/reader.md §3 · reader-R3 ~ R7 · R69 ~ R71.
 * <p>
 * {@code storyline} · {@code event} · {@code article} · {@code digest} · {@code user} 의 공개 조회만 부르고 응답 모양을 정한다. 세션 사용자가 볼 수
 * 있는가는 {@code user} 가 정한다 — 타임라인은 {@link UserStorylineSummaries#summariesOf} 가 빈 값이면 없는 스토리라인과 같은 404, 카드는
 * {@link ViewableStorylines#cardable} 에 들지 않으면 뺀다. 두 처리기 모두 세션이 필요하고 키 관문 뒤다(키 없이 여는 표시 · 요청 방어 표시가
 * 없다). 트랜잭션을 열지 않는다 — 여러 공개 조회는 한 스냅숏이 아니다.
 */
@WebRole
@RestController
class StorylineScreenController {

	private final StorylineDirectory storylines;

	private final UserStorylineSummaries summaries;

	private final ViewableStorylines viewable;

	private final StorylineTitles titles;

	private final ReceivedMarks received;

	StorylineScreenController(StorylineDirectory storylines, EventDirectory events, ArticleDirectory articles,
			ReceivedArticles received, UserStorylineSummaries summaries, ViewableStorylines viewable) {
		this.storylines = Objects.requireNonNull(storylines, "storylines");
		this.summaries = Objects.requireNonNull(summaries, "summaries");
		this.viewable = Objects.requireNonNull(viewable, "viewable");
		this.titles = new StorylineTitles(events, new ScreenArticles(articles));
		this.received = new ReceivedMarks(events, received);
	}

	@GetMapping("/api/storylines/{id}")
	@ApiResponse(responseCode = "200", description = "OK", useReturnTypeSchema = true)
	@ApiResponse(responseCode = "404", description = "없는 스토리라인이거나 세션 사용자가 볼 수 없는 스토리라인이다",
			content = @Content(mediaType = MediaType.APPLICATION_PROBLEM_JSON_VALUE,
					schema = @Schema(implementation = ApiProblem.class)))
	StorylineTimelineResponse storylineTimeline(UserId user,
			@Parameter(description = "스토리라인 ID — 합쳐진 스토리라인이면 남는 스토리라인을 낸다") @PathVariable long id) {
		StorylineView view = this.storylines.find(ScreenRequests.storyline(id))
			.orElseThrow(() -> ScreenRequests.unknownStoryline(id));
		Relations relations = Relations.of(view, this.storylines.relationsOf(view.id()));
		Map<StorylineId, StorylineView> related = this.storylines.findAll(relations.all());
		Set<StorylineId> asked = new LinkedHashSet<>();
		asked.add(view.id());
		related.values().forEach(other -> asked.add(other.id()));
		Map<StorylineId, List<UserStorylineSummaryTop>> held = summariesOf(user, List.copyOf(asked));
		// 볼 수 없는 스토리라인은 없는 스토리라인과 같은 404 다 — 응답으로 있음 · 없음을 가르지 않는다
		List<UserStorylineSummaryTop> own = held.get(view.id());
		if (own == null) {
			throw ScreenRequests.unknownStoryline(id);
		}
		List<StorylineEvent> timeline = this.storylines.events(view.id());
		// 대표 기사는 한 응답에 한 번 — 카드 · 타임라인 사건 · 상위와 관계 상대의 대표 사건을 모은다
		Map<EventId, NewsArticleResponse> titles = this.titles.of(Stream
			.concat(Stream.concat(Stream.of(view.representativeEvent()),
					timeline.stream().map(event -> event.event().id())),
					related.values().stream().map(StorylineView::representativeEvent))
			.toList());
		Map<EventId, LocalDate> marks = this.received.of(user,
				timeline.stream().map(event -> event.event().id()).toList());
		List<TimelineEventResponse> events = timeline.stream()
			.map(event -> new TimelineEventResponse(event.event().id().value(), event.direct(),
					event.event().articleCount(), event.event().firstArticleAt(), event.event().lastArticleAt(),
					titles.get(event.event().id()), marks.get(event.event().id())))
			.toList();
		Set<StorylineId> viewable = held.keySet();
		StorylineRefResponse parent = (view.parent() == null) ? null
				: refs(List.of(view.parent()), related, titles, viewable).stream().findFirst().orElse(null);
		return new StorylineTimelineResponse(StorylineCardResponse.of(view, titles.get(view.representativeEvent())),
				parent, refs(relations.children(), related, titles, viewable),
				refs(relations.preceding(), related, titles, viewable),
				refs(relations.following(), related, titles, viewable), events,
				own.stream().map(TimelineSummaryResponse::of).toList());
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
		Set<StorylineId> timelines = summariesOf(user, requested).keySet();
		Map<StorylineId, StorylineView> found = this.storylines.findAll(
				requested.stream().filter(cardable::contains).toList());
		Map<EventId, NewsArticleResponse> titles = this.titles
			.of(found.values().stream().map(StorylineView::representativeEvent).toList());
		List<StorylineCardEntryResponse> cards = new ArrayList<>();
		for (StorylineId id : requested) {
			StorylineView view = found.get(id);
			if (view != null) {
				cards.add(new StorylineCardEntryResponse(id.value(),
						StorylineCardResponse.of(view, titles.get(view.representativeEvent())), timelines.contains(id)));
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
	 * 관계 상대 — findAll 이 낸 값(합쳐졌으면 남는 쪽)으로, 그새 없어진 상대는 빼고 같은 ID 는 한 번. 볼 수 있는가는 남는 쪽 ID 로 본다
	 */
	private static List<StorylineRefResponse> refs(List<StorylineId> ids, Map<StorylineId, StorylineView> related,
			Map<EventId, NewsArticleResponse> titles, Set<StorylineId> viewable) {
		Set<Long> seen = new LinkedHashSet<>();
		List<StorylineRefResponse> refs = new ArrayList<>();
		for (StorylineId id : ids) {
			StorylineView view = related.get(id);
			if (view != null && seen.add(view.id().value())) {
				NewsArticleResponse title = titles.get(view.representativeEvent());
				refs.add(new StorylineRefResponse(view.id().value(), (title == null) ? null : title.title(),
						view.state(), viewable.contains(view.id())));
			}
		}
		return refs;
	}

	/**
	 * 보고 있는 스토리라인 S 기준의 관계 나누기 — reader-R4. 포함의 S 가 뒤인 고리(상위)는 담지 않는다 — 상위는 {@link StorylineView#parent}
	 * 하나로 정한다.
	 */
	private record Relations(@Nullable StorylineId parent, List<StorylineId> children, List<StorylineId> preceding,
			List<StorylineId> following) {

		static Relations of(StorylineView self, List<StorylineRelationView> relations) {
			List<StorylineId> children = new ArrayList<>();
			List<StorylineId> preceding = new ArrayList<>();
			List<StorylineId> following = new ArrayList<>();
			for (StorylineRelationView relation : relations) {
				boolean source = relation.source().equals(self.id());
				// switch 식 — 관계 종류가 늘면 컴파일 오류가 난다. 포함의 S 가 뒤인 고리(상위)는 담지 않는다
				Optional<List<StorylineId>> into = switch (relation.kind()) {
					case CONTAINS -> source ? Optional.of(children) : Optional.empty();
					case FOLLOWS -> Optional.of(source ? following : preceding);
				};
				into.ifPresent(list -> list.add(source ? relation.target() : relation.source()));
			}
			return new Relations(self.parent(), children, preceding, following);
		}

		/** findAll 로 한 번에 읽을 ID — 상위와 관계 상대 */
		Collection<StorylineId> all() {
			Set<StorylineId> all = new LinkedHashSet<>();
			if (this.parent != null) {
				all.add(this.parent);
			}
			all.addAll(this.children);
			all.addAll(this.preceding);
			all.addAll(this.following);
			return all;
		}

	}

}
