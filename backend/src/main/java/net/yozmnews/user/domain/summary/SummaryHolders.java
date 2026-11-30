package net.yozmnews.user.domain.summary;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;

import org.jspecify.annotations.Nullable;

/**
 * 스토리라인이 든 정리된 사용자 스토리라인 — 정본 · docs/specs/user.md §5 · user-R143.
 * <p>
 * 받은 스토리라인과 저장한 추적 대상을 모두 지금 꼭대기로 풀어 둔 값을 받아, 꼭대기가 같은 것끼리 맞춘다. 저장한 추적 대상이 그 뒤 합쳐졌거나
 * 새 상위 아래로 들었어도 지금 꼭대기로 맞춰진다. 풀기 자체는 부르는 쪽이 {@code storyline} 의 꼭대기 조회로 한다.
 */
public final class SummaryHolders {

	private SummaryHolders() {
	}

	/**
	 * @param askedTops 받은 스토리라인 ID → 지금 꼭대기 — 없는 스토리라인은 들지 않는다
	 * @param summaries 그 사용자의 정리된 사용자 스토리라인
	 * @param memberTops 저장한 추적 대상 ID → 지금 꼭대기 — 지워진 스토리라인은 들지 않는다
	 * @return 받은 ID → 그 꼭대기를 가진 정리(사용자 스토리라인 ID 순, 비지 않음) — 그런 것이 없는 받은 ID 는 빠진다
	 */
	public static Map<Long, List<Holder>> of(Map<Long, Long> askedTops, List<HeldSummary> summaries,
			Map<Long, Long> memberTops) {
		Objects.requireNonNull(askedTops, "askedTops");
		Objects.requireNonNull(summaries, "summaries");
		Objects.requireNonNull(memberTops, "memberTops");
		List<HeldSummary> byId = summaries.stream().sorted(Comparator.comparingLong(HeldSummary::userStorylineId)).toList();
		Map<Long, List<Holder>> byTop = new LinkedHashMap<>();
		for (long top : new TreeSet<>(askedTops.values())) {
			List<Holder> holders = new ArrayList<>();
			for (HeldSummary summary : byId) {
				Set<Long> members = new TreeSet<>();
				summary.members().stream().filter(member -> Long.valueOf(top).equals(memberTops.get(member))).forEach(members::add);
				if (!members.isEmpty()) {
					holders.add(new Holder(summary.userStorylineId(), summary.title(), top, text(top, members, summary.topTexts())));
				}
			}
			if (!holders.isEmpty()) {
				byTop.put(top, List.copyOf(holders));
			}
		}
		Map<Long, List<Holder>> found = new LinkedHashMap<>();
		askedTops.forEach((asked, top) -> {
			List<Holder> holders = byTop.get(top);
			if (holders != null) {
				found.put(asked, holders);
			}
		});
		return found;
	}

	/** 지금 꼭대기가 {@code top} 인 저장 추적 대상의 글 가운데 글이 있는 것 — {@code top} 과 같은 ID 의 것, 없으면 ID 가 가장 작은 것 */
	private static @Nullable SummaryText text(long top, Set<Long> members, Map<Long, SummaryText> texts) {
		SummaryText same = texts.get(top);
		if (members.contains(top) && same != null && !same.none()) {
			return same;
		}
		for (long member : members) {
			SummaryText text = texts.get(member);
			if (text != null && !text.none()) {
				return text;
			}
		}
		return null;
	}

	/**
	 * 정리된 사용자 스토리라인 하나 — 맞추기의 재료.
	 *
	 * @param userStorylineId 사용자 스토리라인 ID
	 * @param title 사용자 스토리라인 전체의 제목
	 * @param members 저장한 추적 대상
	 * @param topTexts 저장한 추적 대상마다의 글 — 정리 때의 꼭대기 ID 가 키다
	 */
	public record HeldSummary(long userStorylineId, String title, Set<Long> members, Map<Long, SummaryText> topTexts) {

		public HeldSummary {
			Objects.requireNonNull(title, "title");
			members = Set.copyOf(Objects.requireNonNull(members, "members"));
			topTexts = Map.copyOf(Objects.requireNonNull(topTexts, "topTexts"));
		}

	}

	/**
	 * 받은 스토리라인이 든 정리 하나.
	 *
	 * @param userStorylineId 사용자 스토리라인 ID
	 * @param title 사용자 스토리라인 전체의 제목
	 * @param top 받은 스토리라인의 지금 꼭대기
	 * @param text 그 꼭대기의 글 — 없으면 null
	 */
	public record Holder(long userStorylineId, String title, long top, @Nullable SummaryText text) {

		public Holder {
			Objects.requireNonNull(title, "title");
		}

	}

}
