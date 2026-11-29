package net.yozmnews.user.application;

import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import net.yozmnews.platform.UserId;
import net.yozmnews.storyline.StorylineId;
import net.yozmnews.user.UserStorylineSummaries;
import net.yozmnews.user.ViewableStorylines;
import net.yozmnews.user.domain.subscription.CardScope;
import net.yozmnews.user.domain.subscription.StorylineSubscriptionRepository;
import net.yozmnews.user.domain.userstoryline.UserStorylineRepository;
import net.yozmnews.user.domain.userstoryline.UserStorylineRow;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@link ViewableStorylines} 의 구현 — 공용 타임라인을 볼 수 있는 스토리라인({@link UserStorylineSummaries#summariesOf})에 추적 중인 사용자
 * 스토리라인의 저장한 헤드와 사용자가 직접 한 구독 이력의 스토리라인을 더해 {@link CardScope} 로 가린다. docs/specs/user.md §4 · user-R144
 * <p>
 * 읽기 전용 트랜잭션 하나에서 읽는다. 쓰지 않고, 사용자 스토리라인을 맞추지 않는다 — 추적 목록 화면은 목록을 읽을 때 맞춘 뒤 카드를 물으므로 저장한
 * 헤드가 그 목록의 헤드다. 헤드 열이 생기기 전에 저장된 개체(헤드가 비어 있음)는 헤드로 보지 않는다.
 */
@Service
class ViewableStorylinesService implements ViewableStorylines {

	private final UserStorylineSummaries summaries;

	private final UserStorylineRepository userStorylines;

	private final StorylineSubscriptionRepository history;

	private final CurrentStorylines current;

	ViewableStorylinesService(UserStorylineSummaries summaries, UserStorylineRepository userStorylines,
			StorylineSubscriptionRepository history, CurrentStorylines current) {
		this.summaries = Objects.requireNonNull(summaries, "summaries");
		this.userStorylines = Objects.requireNonNull(userStorylines, "userStorylines");
		this.history = Objects.requireNonNull(history, "history");
		this.current = Objects.requireNonNull(current, "current");
	}

	@Override
	@Transactional(readOnly = true)
	public Set<StorylineId> cardable(UserId user, Collection<StorylineId> storylines) {
		Objects.requireNonNull(user, "user");
		Set<StorylineId> asked = new LinkedHashSet<>(Objects.requireNonNull(storylines, "storylines"));
		if (asked.size() > UserStorylineSummaries.MAX_STORYLINES) {
			throw new IllegalArgumentException("스토리라인이 상한보다 많다: " + asked.size());
		}
		if (asked.isEmpty()) {
			return Set.of();
		}
		Map<Long, Long> resolved = this.current.resolve(asked.stream().map(StorylineId::value).toList());
		Map<Long, Long> askedSurvivors = new LinkedHashMap<>();
		asked.forEach(id -> {
			Long survivor = resolved.get(id.value());
			if (survivor != null) {
				askedSurvivors.put(id.value(), survivor);
			}
		});
		Set<Long> held = this.summaries.summariesOf(user, asked)
			.keySet()
			.stream()
			.map(StorylineId::value)
			.collect(Collectors.toSet());
		Set<Long> trackedHeads = new HashSet<>();
		for (UserStorylineRow row : this.userStorylines.load(user)) {
			if (row.subscribedAt() != null && row.head() != null) {
				trackedHeads.add(row.head());
			}
		}
		Set<Long> historySurvivors = new HashSet<>(
				this.current.resolve(List.copyOf(this.history.userStorylineIds(user))).values());
		return CardScope.of(askedSurvivors, held, trackedHeads, historySurvivors)
			.stream()
			.map(StorylineId::new)
			.collect(Collectors.toUnmodifiableSet());
	}

}
