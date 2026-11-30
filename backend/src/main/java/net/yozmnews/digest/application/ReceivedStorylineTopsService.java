package net.yozmnews.digest.application;

import java.util.Objects;
import java.util.Set;

import net.yozmnews.digest.DigestDirectory;
import net.yozmnews.platform.UserId;
import net.yozmnews.storyline.StorylineId;
import net.yozmnews.user.ReceivedStorylineTops;
import org.springframework.stereotype.Service;

/**
 * {@code user} 가 선언한 {@link ReceivedStorylineTops} 의 구현 — 그 사용자의 날짜별로 보이는 다이제스트 항목 가운데 그 꼭대기에
 * 묶인 것이 하나라도 있는지를 {@link DigestDirectory#itemsOfStorylines} 로 본다. 저장한 꼭대기를 지금 꼭대기로 푸는 일은 그 조회가 한다.
 * docs/specs/digest.md §4 · digest-R245
 * <p>
 * 읽기만 한다. 부르는 쪽의 트랜잭션이 있으면 그 안에서 읽는다.
 */
@Service
class ReceivedStorylineTopsService implements ReceivedStorylineTops {

	private final DigestDirectory digests;

	ReceivedStorylineTopsService(DigestDirectory digests) {
		this.digests = Objects.requireNonNull(digests, "digests");
	}

	@Override
	public boolean received(UserId user, StorylineId top) {
		Objects.requireNonNull(user, "user");
		Objects.requireNonNull(top, "top");
		return !this.digests.itemsOfStorylines(user, Set.of(top), null, 1).items().isEmpty();
	}

}
