package net.yozmnews.user.application;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import net.yozmnews.article.ArticleId;
import net.yozmnews.event.EventDirectory;
import net.yozmnews.event.EventId;
import net.yozmnews.feedback.EventFeedback;
import net.yozmnews.feedback.FeedbackChange;
import net.yozmnews.platform.UserId;
import net.yozmnews.storyline.StorylineDirectory;
import net.yozmnews.storyline.StorylineId;
import net.yozmnews.tag.ActiveEvaluations;
import net.yozmnews.tag.ArticleGroupFacts;
import net.yozmnews.tag.TagSetId;
import net.yozmnews.user.DigestExposure;
import net.yozmnews.user.DigestExposures;
import net.yozmnews.user.StorylineSubscriptionChange;
import net.yozmnews.user.StorylineSubscriptionDirectory;
import net.yozmnews.user.TopicSubscriptionChanges;
import net.yozmnews.user.TopicSubscriptionHistory;
import net.yozmnews.user.UserStorylineDirectory;
import net.yozmnews.user.UserStorylineView;
import net.yozmnews.user.domain.interest.InterestFormula;
import net.yozmnews.user.domain.interest.InterestRecord;
import net.yozmnews.user.domain.interest.InterestSignals;
import net.yozmnews.user.domain.interest.InterestWindow;
import net.yozmnews.user.domain.interest.UserStorylines;
import org.springframework.stereotype.Service;

/**
 * 관심도의 재료를 범위 하나에서 읽는다 — 노출 행({@link DigestExposures} — 다이제스트 날짜 · 몫) · 좋아요 / 싫어요 이력({@code feedback} — 행마다 지금
 * 사건) · 주제 구독 변경 · 스토리라인 구독 변경({@code user}) · 노출 사건의 주제(소속 기사의 평가 — {@code tag}) · 노출 사건의 꼭대기와 구독
 * 스토리라인의 꼭대기({@code storyline}) · 사용자 스토리라인 묶음({@code user} 의 {@link UserStorylineDirectory} — 같은 범위의 신호로 낸
 * 것, 쓰지 않는다). 노출 행의 사건은 {@code event} 로 지금 사건으로 풀고, 지운 사건의 행은 버린다. 기준 시각마다 창으로 자르는 일은
 * {@link InterestWindow}, 행을 고르는 판단은 {@link InterestSignals}, 계산은 {@link InterestFormula} 가 한다.
 * docs/specs/digest.md §4 · §5
 * <p>
 * 트랜잭션 없이 조회를 차례로 부른다. 사용자를 인자로 받는다 — 화면 경로에서는 세션 사용자로만 부른다.
 */
@Service
class InterestMaterials {

	private final DigestExposures exposures;

	private final EventFeedback feedback;

	private final ActiveEvaluations activeEvaluations;

	private final TopicSubscriptionHistory topicHistory;

	private final StorylineSubscriptionDirectory storylineSubscriptions;

	private final StorylineDirectory storylines;

	private final EventDirectory events;

	private final UserStorylineDirectory userStorylines;

	InterestMaterials(DigestExposures exposures, EventFeedback feedback, ActiveEvaluations activeEvaluations,
			TopicSubscriptionHistory topicHistory, StorylineSubscriptionDirectory storylineSubscriptions,
			StorylineDirectory storylines, EventDirectory events, UserStorylineDirectory userStorylines) {
		this.exposures = Objects.requireNonNull(exposures, "exposures");
		this.feedback = Objects.requireNonNull(feedback, "feedback");
		this.activeEvaluations = Objects.requireNonNull(activeEvaluations, "activeEvaluations");
		this.topicHistory = Objects.requireNonNull(topicHistory, "topicHistory");
		this.storylineSubscriptions = Objects.requireNonNull(storylineSubscriptions, "storylineSubscriptions");
		this.storylines = Objects.requireNonNull(storylines, "storylines");
		this.events = Objects.requireNonNull(events, "events");
		this.userStorylines = Objects.requireNonNull(userStorylines, "userStorylines");
	}

	/**
	 * @param active 맞출 활성 태그 체계 버전
	 * @param from 범위 시작(포함) — 첫 기준 시각의 창 시작({@link InterestWindow#start})
	 * @param to 범위 끝(제외)
	 * @return 범위의 재료. 재료의 키를 푼 활성 버전이 {@code active} 와 다르면 빈 값 — 부르는 쪽이 처음부터 다시 한다
	 * @throws IllegalArgumentException {@code from} 이 {@code to} 보다 늦을 때
	 */
	Optional<InterestRecord> read(UserId user, TagSetId active, Instant from, Instant to) {
		Objects.requireNonNull(user, "user");
		Objects.requireNonNull(active, "active");
		List<DigestExposure> exposed = current(this.exposures.of(user, from, to));
		Optional<Map<EventId, Set<String>>> subtopics = subtopics(
				exposed.stream().map(DigestExposure::event).distinct().toList(), active);
		if (subtopics.isEmpty()) {
			return Optional.empty();
		}
		List<FeedbackChange> reactions = this.feedback.changes(user, from, to);
		TopicSubscriptionChanges topics = this.topicHistory.changes(user, from, to);
		if (!topics.tagSet().equals(active)) {
			return Optional.empty();
		}
		List<StorylineSubscriptionChange> storylineChanges = this.storylineSubscriptions.changes(user, from, to);
		Map<EventId, List<StorylineId>> tops = new HashMap<>();
		for (List<EventId> chunk : Chunks.of(exposed.stream().map(DigestExposure::event).toList(),
				StorylineDirectory.MAX_TOP_EVENTS)) {
			tops.putAll(this.storylines.topsOf(chunk));
		}
		Map<StorylineId, StorylineId> storylineTops = new HashMap<>();
		for (List<StorylineId> chunk : Chunks.of(InterestSignals.storylinesToRead(storylineChanges),
				StorylineDirectory.MAX_TOP_STORYLINES)) {
			storylineTops.putAll(this.storylines.topsOfStorylines(chunk));
		}
		return Optional.of(new InterestRecord(active, exposed, subtopics.get(), tops, reactions, topics.changes(),
				storylineChanges, storylineTops, userStorylines(this.userStorylines.of(user, from, to))));
	}

	/** {@code user} 의 사용자 스토리라인을 묶음으로 옮긴다 — 묶음 번호는 받은 순서다. 갈라지기 전 꼭대기는 묶음 여럿에 든다 */
	private static UserStorylines userStorylines(List<UserStorylineView> userStorylines) {
		Map<StorylineId, Set<Integer>> userStorylinesOfTop = new HashMap<>();
		Set<Integer> tracked = new HashSet<>();
		for (int index = 0; index < userStorylines.size(); index++) {
			UserStorylineView view = userStorylines.get(index);
			for (StorylineId top : view.tops()) {
				userStorylinesOfTop.computeIfAbsent(top, ignored -> new HashSet<>()).add(index);
			}
			if (view.tracked()) {
				tracked.add(index);
			}
		}
		return new UserStorylines(userStorylinesOfTop, tracked);
	}

	/**
	 * 노출 행의 사건을 지금 사건으로 푼다 — {@link EventDirectory#MAX_RESOLVE_EVENTS} 씩 나눠 묻고, 지운 사건의 행은 버린다. 순서 그대로
	 */
	private List<DigestExposure> current(List<DigestExposure> rows) {
		List<EventId> ids = rows.stream().map(DigestExposure::event).distinct().toList();
		Map<EventId, EventId> current = new HashMap<>();
		for (int i = 0; i < ids.size(); i += EventDirectory.MAX_RESOLVE_EVENTS) {
			int end = Math.min(ids.size(), i + EventDirectory.MAX_RESOLVE_EVENTS);
			current.putAll(this.events.currentOf(ids.subList(i, end)));
		}
		List<DigestExposure> resolved = new ArrayList<>(rows.size());
		for (DigestExposure row : rows) {
			EventId now = current.get(row.event());
			if (now != null) {
				resolved.add(row.withEvent(now));
			}
		}
		return resolved;
	}

	/**
	 * 노출한 (지금) 사건마다 사건의 주제 — 평가 있는 소속 기사 전부를 한 묶음으로 센다({@link ActiveEvaluations#groupFacts}). 평가 있는 소속 기사가 없는
	 * 사건은 빠진다. 버전이 어긋나면 빈 값
	 */
	private Optional<Map<EventId, Set<String>>> subtopics(List<EventId> events, TagSetId active) {
		Map<EventId, List<ArticleId>> members = events.isEmpty() ? Map.of() : this.events.articleIdsOf(events);
		Optional<Map<EventId, ArticleGroupFacts>> facts = this.activeEvaluations.groupFacts(members, active);
		if (facts.isEmpty()) {
			return Optional.empty();
		}
		Map<EventId, Set<String>> subtopics = new HashMap<>();
		facts.get().forEach((event, ofEvent) -> subtopics.put(event, ofEvent.subtopics()));
		return Optional.of(subtopics);
	}

}
