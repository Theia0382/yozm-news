package net.yozmnews.user.domain.subscription;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 카드를 볼 수 있는 스토리라인 — 정본 · docs/specs/user.md §5 · user-R144.
 * <p>
 * 공용 타임라인을 볼 수 있는 스토리라인에 더해, 그 사용자의 흐름 추적 목록과 구독 이력에 나오는 스토리라인의 카드를 연다. 추적 목록 · 이력의
 * 제목은 카드로 붙기 때문이다. 풀기(합쳐졌으면 남는 쪽)는 부르는 쪽이 {@code storyline} 의 여럿 찾기로 한다.
 */
public final class CardScope {

	private CardScope() {
	}

	/**
	 * @param askedSurvivors 받은 스토리라인 ID → 남는 스토리라인 ID — 없는 스토리라인은 들지 않는다
	 * @param held 받은 ID 가운데 정리된 사용자 스토리라인에 드는 것 — 공용 타임라인을 볼 수 있는 것
	 * @param trackedHeads 추적 중인 사용자 스토리라인의 저장한 헤드
	 * @param historySurvivors 그 사용자가 직접 한 구독 이력 행의 스토리라인을 지금 푼 ID
	 * @return 받은 ID 가운데 카드를 볼 수 있는 것 — 받은 순서
	 */
	public static Set<Long> of(Map<Long, Long> askedSurvivors, Set<Long> held, Set<Long> trackedHeads,
			Set<Long> historySurvivors) {
		Objects.requireNonNull(askedSurvivors, "askedSurvivors");
		Objects.requireNonNull(held, "held");
		Objects.requireNonNull(trackedHeads, "trackedHeads");
		Objects.requireNonNull(historySurvivors, "historySurvivors");
		Set<Long> cardable = new LinkedHashSet<>();
		askedSurvivors.forEach((asked, survivor) -> {
			if (held.contains(asked) || trackedHeads.contains(survivor) || historySurvivors.contains(survivor)) {
				cardable.add(asked);
			}
		});
		return cardable;
	}

}
