package net.yozmnews.user.application;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import net.yozmnews.platform.UserId;
import net.yozmnews.storyline.StorylineId;
import net.yozmnews.tag.TagSetId;
import net.yozmnews.user.CandidateInterests;
import net.yozmnews.user.CandidateInterestsDirectory;
import net.yozmnews.user.domain.interest.CandidateInterestLevels;
import net.yozmnews.user.domain.interest.InterestLevels;
import net.yozmnews.user.domain.interest.InterestWindow;
import net.yozmnews.user.domain.interest.StorylineLevels;
import org.springframework.stereotype.Service;

/**
 * 한 기준 시각의 관심을 내는 정본 — 지금의 관심(기준 시각과 창 끝이 모두 부르는 시각)과 후보 선별의 관심(기준 시각은 기간 끝,
 * {@link #of}). 재료는 {@link InterestMaterials} 가 창 [{@link InterestWindow#start}(기준 시각), 창 끝)에서 한 번 읽고, 계산은
 * {@link InterestWindow#levels} 가 한다. 구독 제안의 조회와 거절 때 관심, 스토리라인 판정({@link StorylineStandingService}), 후보
 * 선별({@code digest} 가 {@link CandidateInterestsDirectory} 로)이 함께 쓴다. docs/specs/digest.md §4
 * <p>
 * 트랜잭션 없이 조회를 차례로 부른다. 사용자를 인자로 받는다 — 화면 경로에서는 세션 사용자로만 부른다.
 */
@Service
class CurrentInterests implements CandidateInterestsDirectory {

	private final InterestMaterials materials;

	CurrentInterests(InterestMaterials materials) {
		this.materials = Objects.requireNonNull(materials, "materials");
	}

	/**
	 * @param version 맞출 태그 체계 활성 버전
	 * @param now 기준 시각이자 창 끝
	 * @return 지금의 관심. 재료의 키를 푼 활성 버전이 {@code version} 과 다르면 빈 값 — 부르는 쪽이 처음부터 다시 한다
	 */
	Optional<InterestLevels> levels(UserId user, TagSetId version, Instant now) {
		Objects.requireNonNull(user, "user");
		Objects.requireNonNull(version, "version");
		Objects.requireNonNull(now, "now");
		return this.materials.read(user, version, InterestWindow.start(now), now)
			.map(record -> InterestWindow.levels(record, now, now).topics());
	}

	/**
	 * 지금의 스토리라인 관심과 추적 중인 꼭대기 — {@link #levels} 와 같은 재료 · 같은 창이다.
	 * @param version 맞출 태그 체계 활성 버전
	 * @param now 기준 시각이자 창 끝
	 * @return 재료의 키를 푼 활성 버전이 {@code version} 과 다르면 빈 값 — 부르는 쪽이 처음부터 다시 한다
	 */
	Optional<StorylineInterestsNow> storylines(UserId user, TagSetId version, Instant now) {
		Objects.requireNonNull(user, "user");
		Objects.requireNonNull(version, "version");
		Objects.requireNonNull(now, "now");
		return this.materials.read(user, version, InterestWindow.start(now), now)
			.map(record -> new StorylineInterestsNow(InterestWindow.levels(record, now, now).storylines(),
					record.userStorylines().trackedTops()));
	}

	/**
	 * 후보 선별이 받는 관심 — 기준 시각은 다이제스트 기간 끝, 창 끝은 부르는 시각이다. 재료는 창 [{@link InterestWindow#start}(기준 시각), 창 끝)
	 * 에서 읽되, 창 끝이 창 시작보다 앞이면 재료 범위 끝을 창 시작으로 둔다(빈 범위). 관심 계산은 자르지 않은 창 끝으로 한다.
	 * @param version 맞출 태그 체계 활성 버전
	 * @param reference 기준 시각 — 다이제스트 기간 끝
	 * @param windowEnd 창 끝 — 부르는 시각
	 * @return 재료의 키를 푼 활성 버전이 {@code version} 과 다르면 빈 값 — 부르는 쪽이 처음부터 다시 한다
	 */
	@Override
	public Optional<CandidateInterests> of(UserId user, TagSetId version, Instant reference, Instant windowEnd) {
		Objects.requireNonNull(user, "user");
		Objects.requireNonNull(version, "version");
		Objects.requireNonNull(reference, "reference");
		Objects.requireNonNull(windowEnd, "windowEnd");
		Instant from = InterestWindow.start(reference);
		return this.materials.read(user, version, from, windowEnd.isAfter(from) ? windowEnd : from)
			.map(record -> CandidateInterestLevels.of(InterestWindow.levels(record, reference, windowEnd),
					record.userStorylines().trackedTops()));
	}

	/**
	 * @param levels 꼭대기마다의 스토리라인 관심
	 * @param trackedTops 추적 중인 사용자 스토리라인의 꼭대기
	 */
	record StorylineInterestsNow(StorylineLevels levels, Set<StorylineId> trackedTops) {

		StorylineInterestsNow {
			Objects.requireNonNull(levels, "levels");
			trackedTops = Set.copyOf(Objects.requireNonNull(trackedTops, "trackedTops"));
		}

	}

}
