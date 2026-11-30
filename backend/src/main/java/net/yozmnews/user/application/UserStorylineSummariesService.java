package net.yozmnews.user.application;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import net.yozmnews.platform.UserId;
import net.yozmnews.storyline.StorylineDirectory;
import net.yozmnews.storyline.StorylineId;
import net.yozmnews.user.SummaryUsage;
import net.yozmnews.user.TopSummary;
import net.yozmnews.user.UserStorylineId;
import net.yozmnews.user.UserStorylineSummaries;
import net.yozmnews.user.UserStorylineSummaryRef;
import net.yozmnews.user.UserStorylineSummaryTop;
import net.yozmnews.user.UserStorylineSummaryView;
import net.yozmnews.user.domain.summary.StorylineSummary;
import net.yozmnews.user.domain.summary.StorylineSummaryRepository;
import net.yozmnews.user.domain.summary.SummaryAttempt;
import net.yozmnews.user.domain.summary.SummaryHolders;
import net.yozmnews.user.domain.summary.SummaryHolders.HeldSummary;
import net.yozmnews.user.domain.summary.SummaryHolders.Holder;
import net.yozmnews.user.domain.summary.SummaryText;
import net.yozmnews.user.domain.userstoryline.UserStorylineRepository;
import net.yozmnews.user.domain.userstoryline.UserStorylineRow;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * {@link UserStorylineSummaries} 의 구현 — 저장한 정리 · 시도 기록 · 사용자 스토리라인 행을 읽어 엮는다. docs/specs/user.md §4
 * <p>
 * 읽기 전용 트랜잭션 하나에서 읽는다 — 한 시점의 정리다. 쓰지 않고, 사용자 스토리라인을 맞추지 않으며 설정 행을 잠그지 않는다. 추적 대상의
 * 정본은 저장한 추적 대상({@code user_storyline_members})이다 — 꼭대기마다의 글은 그 꼭대기만 낸다(정리 때의 꼭대기가 추적 대상에서 빠졌으면
 * 그 글은 내지 않고, 정리 뒤에 든 꼭대기는 글 없이 낸다). 스토리라인이 든 정리({@link #summariesOf})는 받은 스토리라인과 저장한 추적 대상을
 * {@code storyline} 의 꼭대기 조회로 지금 꼭대기로 풀어 {@link SummaryHolders} 로 맞춘다 — 그 조회도 이 읽기 전용 트랜잭션 안에서 읽는다.
 */
@Service
class UserStorylineSummariesService implements UserStorylineSummaries {

	private final StorylineSummaryRepository summaries;

	private final UserStorylineRepository userStorylines;

	private final StorylineDirectory storylines;

	UserStorylineSummariesService(StorylineSummaryRepository summaries, UserStorylineRepository userStorylines,
			StorylineDirectory storylines) {
		this.summaries = Objects.requireNonNull(summaries, "summaries");
		this.userStorylines = Objects.requireNonNull(userStorylines, "userStorylines");
		this.storylines = Objects.requireNonNull(storylines, "storylines");
	}

	@Override
	@Transactional(readOnly = true)
	public List<UserStorylineSummaryView> shown(UserId user) {
		Objects.requireNonNull(user, "user");
		return views(user, this.summaries.load(user));
	}

	@Override
	@Transactional(readOnly = true)
	public Optional<UserStorylineSummaryView> find(UserId user, UserStorylineId id) {
		Objects.requireNonNull(user, "user");
		Objects.requireNonNull(id, "id");
		return this.summaries.find(user, id.value()).flatMap(summary -> views(user, List.of(summary)).stream().findFirst());
	}

	@Override
	@Transactional(readOnly = true)
	public Map<StorylineId, List<UserStorylineSummaryTop>> summariesOf(UserId user, Collection<StorylineId> storylines) {
		Objects.requireNonNull(user, "user");
		Set<StorylineId> asked = new LinkedHashSet<>(Objects.requireNonNull(storylines, "storylines"));
		if (asked.size() > MAX_STORYLINES) {
			throw new IllegalArgumentException("스토리라인이 상한보다 많다: " + asked.size());
		}
		if (asked.isEmpty()) {
			return Map.of();
		}
		List<SummaryRow> loaded = summaryRows(user);
		if (loaded.isEmpty()) {
			return Map.of();
		}
		List<HeldSummary> held = new ArrayList<>();
		Set<Long> resolving = new LinkedHashSet<>();
		asked.forEach(id -> resolving.add(id.value()));
		for (SummaryRow loadedRow : loaded) {
			StorylineSummary summary = loadedRow.summary();
			UserStorylineRow row = loadedRow.row();
			held.add(new HeldSummary(summary.userStorylineId(), summary.whole().title(), row.members(), summary.tops()));
			resolving.addAll(row.members());
		}
		Map<Long, Long> tops = topsOf(resolving);
		Map<Long, Long> askedTops = new LinkedHashMap<>();
		asked.forEach(id -> {
			Long top = tops.get(id.value());
			if (top != null) {
				askedTops.put(id.value(), top);
			}
		});
		Map<StorylineId, List<UserStorylineSummaryTop>> found = new LinkedHashMap<>();
		SummaryHolders.of(askedTops, held, tops)
			.forEach((id, holders) -> found.put(new StorylineId(id),
					holders.stream().map(UserStorylineSummariesService::summaryTop).toList()));
		return Map.copyOf(found);
	}

	@Override
	@Transactional(readOnly = true)
	public Set<StorylineId> summarizedMembers(UserId user) {
		Objects.requireNonNull(user, "user");
		Set<StorylineId> members = new LinkedHashSet<>();
		summaryRows(user).forEach(loaded -> loaded.row().members().forEach(member -> members.add(new StorylineId(member))));
		return Set.copyOf(members);
	}

	/**
	 * 그 사용자의 정리와 그 사용자 스토리라인 행 — 볼 수 있는 꼭대기의 저장 값은 이 행들의 추적 대상이다({@link #summariesOf} ·
	 * {@link #summarizedMembers} 가 함께 쓴다). 행이 없는 정리(그새 사용자 스토리라인이 지워짐)는 빠진다
	 */
	private List<SummaryRow> summaryRows(UserId user) {
		List<StorylineSummary> loaded = this.summaries.load(user);
		if (loaded.isEmpty()) {
			return List.of();
		}
		Map<Long, UserStorylineRow> rows = this.userStorylines.load(user)
			.stream()
			.collect(Collectors.toMap(UserStorylineRow::id, row -> row));
		List<SummaryRow> found = new ArrayList<>();
		for (StorylineSummary summary : loaded) {
			UserStorylineRow row = rows.get(summary.userStorylineId());
			if (row != null) {
				found.add(new SummaryRow(summary, row));
			}
		}
		return found;
	}

	/** 정리 하나와 그 사용자 스토리라인 행 */
	private record SummaryRow(StorylineSummary summary, UserStorylineRow row) {
	}

	/** 받은 ID 마다 지금 꼭대기 — {@link StorylineDirectory#MAX_TOP_STORYLINES} 씩 묻는다. 지워진 스토리라인은 빠진다 */
	private Map<Long, Long> topsOf(Set<Long> ids) {
		List<StorylineId> all = ids.stream().map(StorylineId::new).toList();
		Map<Long, Long> tops = new HashMap<>();
		for (int from = 0; from < all.size(); from += StorylineDirectory.MAX_TOP_STORYLINES) {
			this.storylines
				.topsOfStorylines(all.subList(from, Math.min(all.size(), from + StorylineDirectory.MAX_TOP_STORYLINES)))
				.forEach((requested, top) -> tops.put(requested.value(), top.value()));
		}
		return tops;
	}

	private static UserStorylineSummaryTop summaryTop(Holder holder) {
		StorylineId top = new StorylineId(holder.top());
		SummaryText text = holder.text();
		return new UserStorylineSummaryTop(
				new UserStorylineSummaryRef(new UserStorylineId(holder.userStorylineId()), holder.title()),
				(text == null) ? TopSummary.without(top) : new TopSummary(top, text.title(), text.summary(), text.recent()));
	}

	/** 정리를 받은 순서대로 엮는다 — 사용자 스토리라인 행이 없는 정리는 뺀다(읽는 사이 지워진 것) */
	private List<UserStorylineSummaryView> views(UserId user, List<StorylineSummary> summaries) {
		if (summaries.isEmpty()) {
			return List.of();
		}
		Map<Long, UserStorylineRow> rows = this.userStorylines.load(user)
			.stream()
			.collect(Collectors.toMap(UserStorylineRow::id, row -> row));
		Map<Long, SummaryAttempt> attempts = this.summaries.attempts(user)
			.stream()
			.collect(Collectors.toMap(SummaryAttempt::userStorylineId, attempt -> attempt));
		List<UserStorylineSummaryView> views = new ArrayList<>();
		for (StorylineSummary summary : summaries) {
			UserStorylineRow row = rows.get(summary.userStorylineId());
			if (row == null) {
				continue;
			}
			List<TopSummary> tops = new ArrayList<>();
			for (Long member : new TreeSet<>(row.members())) {
				SummaryText text = summary.tops().get(member);
				tops.add((text == null || text.none()) ? TopSummary.without(new StorylineId(member))
						: new TopSummary(new StorylineId(member), text.title(), text.summary(), text.recent()));
			}
			SummaryAttempt attempt = attempts.get(summary.userStorylineId());
			views.add(new UserStorylineSummaryView(new UserStorylineId(summary.userStorylineId()), handle(row),
					summary.whole().title(),
					summary.whole().summary(), summary.whole().recent(), row.subscribedAt() != null,
					row.members().stream().map(StorylineId::new).collect(Collectors.toUnmodifiableSet()), tops,
					new SummaryUsage(summary.provider(), summary.model(), summary.inputTokens(), summary.outputTokens(),
							(attempt == null) ? 0 : attempt.calls(), (attempt == null) ? 0 : attempt.totalInputTokens(),
							(attempt == null) ? 0 : attempt.totalOutputTokens()),
					summary.createdAt(), summary.updatedAt()));
		}
		return List.copyOf(views);
	}

	/**
	 * 저장한 헤드 — 헤드 열이 생기기 전에 저장된 개체(그 사용자의 다음 저장하는 맞추기 전까지)는 저장한 추적 대상 가운데 가장 작은 꼭대기. 이 대체는
	 * 여기 한 곳뿐이다 — 맞춘 값을 쓰는 다른 자리는 헤드가 비지 않는다
	 */
	private static StorylineId handle(UserStorylineRow row) {
		return new StorylineId((row.head() != null) ? row.head() : new TreeSet<>(row.members()).first());
	}

}
