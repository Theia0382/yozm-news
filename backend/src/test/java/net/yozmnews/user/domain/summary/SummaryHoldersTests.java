package net.yozmnews.user.domain.summary;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.Set;

import net.yozmnews.user.domain.summary.SummaryHolders.HeldSummary;
import net.yozmnews.user.domain.summary.SummaryHolders.Holder;
import org.junit.jupiter.api.Test;

/**
 * 스토리라인이 든 정리 — 받은 스토리라인과 저장한 추적 대상을 지금 꼭대기로 맞춘다. 갈라지기 전 꼭대기는 정리 여럿, 사용자 스토리라인 ID 순.
 * 글은 지금 꼭대기와 같은 ID 의 저장 추적 대상 글, 없으면 ID 가 가장 작은 것의 글이고 글 없음은 건너뛴다.
 * <p>
 * 지키는 규칙: docs/specs/user.md §5 user-R143. 기대값은 손으로 쓴 값이다.
 */
class SummaryHoldersTests {

	private static final SummaryText LEFT = new SummaryText("왼앞", "요약", "최근");

	private static final SummaryText RIGHT = new SummaryText("오른앞", "요약", "최근");

	@Test
	void anAskedStorylineIsHeldByEverySummaryWhoseStoredMemberHasTheSameCurrentTop() {
		// 꼭대기 10 을 두 정리가 함께 가진다(갈라지기 전) — 정리는 ID 순으로 받지 않아도 ID 순으로 낸다
		List<HeldSummary> summaries = List.of(new HeldSummary(7, "오른쪽", Set.of(10L, 30L), Map.of(10L, RIGHT)),
				new HeldSummary(3, "왼쪽", Set.of(10L, 20L), Map.of(10L, LEFT)));
		Map<Long, Long> memberTops = Map.of(10L, 10L, 20L, 20L, 30L, 30L);

		Map<Long, List<Holder>> found = SummaryHolders.of(Map.of(10L, 10L, 30L, 30L, 99L, 99L), summaries, memberTops);

		assertThat(found).isEqualTo(Map.of(10L, List.of(new Holder(3, "왼쪽", 10, LEFT), new Holder(7, "오른쪽", 10, RIGHT)),
				30L, List.of(new Holder(7, "오른쪽", 30, null))));
		// 대조 — 어느 정리에도 없는 꼭대기 99 는 빠진다
		assertThat(found).doesNotContainKey(99L);
	}

	@Test
	void aStoredMemberThatMovedUnderANewParentStillHoldsTheParentsTree() {
		// 저장한 추적 대상 10 의 지금 꼭대기가 40(새 상위). 받은 41(40 의 하위) · 10 · 40 모두 꼭대기 40
		List<HeldSummary> summaries = List.of(new HeldSummary(3, "흐름", Set.of(10L), Map.of(10L, LEFT)));

		Map<Long, List<Holder>> found = SummaryHolders.of(Map.of(41L, 40L, 10L, 40L, 40L, 40L), summaries,
				Map.of(10L, 40L));

		Holder expected = new Holder(3, "흐름", 40, LEFT);
		assertThat(found).isEqualTo(Map.of(41L, List.of(expected), 10L, List.of(expected), 40L, List.of(expected)));
	}

	@Test
	void theTextIsTheOneOfTheMemberEqualToTheTopThenTheSmallestMemberWithText() {
		// 저장한 추적 대상 셋이 모두 지금 꼭대기 12 로 풀린다(합쳐짐 · 하위로 듦). 12 의 글이 있으면 그것
		Map<Long, Long> allTo12 = Map.of(11L, 12L, 12L, 12L, 13L, 12L);
		List<HeldSummary> withSame = List.of(
				new HeldSummary(3, "흐름", Set.of(11L, 12L, 13L), Map.of(11L, LEFT, 12L, RIGHT, 13L, LEFT)));
		assertThat(SummaryHolders.of(Map.of(12L, 12L), withSame, allTo12).get(12L))
			.containsExactly(new Holder(3, "흐름", 12, RIGHT));

		// 12 의 글이 없음(NONE)이면 글이 있는 것 가운데 ID 가 가장 작은 것 — 11 의 글도 없음이면 13
		List<HeldSummary> withoutSame = List.of(new HeldSummary(3, "흐름", Set.of(11L, 12L, 13L),
				Map.of(11L, SummaryText.NONE, 12L, SummaryText.NONE, 13L, LEFT)));
		assertThat(SummaryHolders.of(Map.of(12L, 12L), withoutSame, allTo12).get(12L))
			.containsExactly(new Holder(3, "흐름", 12, LEFT));

		// 12 의 글이 없음이고 11 · 13 모두 글이 있으면 ID 가 작은 11 의 글
		List<HeldSummary> bothOthers = List.of(new HeldSummary(3, "흐름", Set.of(11L, 12L, 13L),
				Map.of(11L, RIGHT, 12L, SummaryText.NONE, 13L, LEFT)));
		assertThat(SummaryHolders.of(Map.of(12L, 12L), bothOthers, allTo12).get(12L))
			.containsExactly(new Holder(3, "흐름", 12, RIGHT));

		// 12 의 글이 남아 있어도 12 가 저장한 추적 대상이 아니면(정리 뒤 추적 대상에서 빠짐) 그 글은 쓰지 않는다
		List<HeldSummary> staleTop = List.of(new HeldSummary(3, "흐름", Set.of(11L), Map.of(11L, LEFT, 12L, RIGHT)));
		assertThat(SummaryHolders.of(Map.of(12L, 12L), staleTop, allTo12).get(12L))
			.containsExactly(new Holder(3, "흐름", 12, LEFT));

		// 모두 글이 없으면 null
		List<HeldSummary> none = List.of(new HeldSummary(3, "흐름", Set.of(11L, 12L), Map.of(11L, SummaryText.NONE)));
		assertThat(SummaryHolders.of(Map.of(12L, 12L), none, allTo12).get(12L))
			.containsExactly(new Holder(3, "흐름", 12, null));
	}

	@Test
	void aDeletedStoredMemberHoldsNothing() {
		// 저장한 추적 대상 10 이 지워져 꼭대기 맵에 없다
		List<HeldSummary> summaries = List.of(new HeldSummary(3, "흐름", Set.of(10L), Map.of(10L, LEFT)));

		assertThat(SummaryHolders.of(Map.of(10L, 10L), summaries, Map.of())).isEmpty();
		assertThat(SummaryHolders.of(Map.of(), summaries, Map.of(10L, 10L))).isEmpty();
	}

}
