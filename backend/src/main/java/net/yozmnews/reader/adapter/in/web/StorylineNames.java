package net.yozmnews.reader.adapter.in.web;

import java.util.List;

import net.yozmnews.user.UserStorylineSummaryTop;
import org.jspecify.annotations.Nullable;

/**
 * 볼 수 있는 공용 스토리라인의 이름 — docs/specs/reader.md §5 reader-R72(쓰는 곳 reader-R23 · R26).
 * <p>
 * 스토리라인은 대표 기사로 부르지 않는다. 세션 사용자의 정리 가운데 그 꼭대기를 가진 것을 사용자 스토리라인 ID 순으로 보아, 꼭대기 글이 있는 첫
 * 정리의 꼭대기 제목이 이름이다. 어느 정리에도 그 꼭대기의 글이 없으면 이름이 없다 — 화면은 ID 로 적는다. 볼 수 있는가는 다시 판정하지 않는다 —
 * {@link net.yozmnews.user.UserStorylineSummaries#summariesOf} 가 낸 값에서 고른다.
 */
final class StorylineNames {

	private StorylineNames() {
	}

	/**
	 * @param summaries 그 스토리라인의 {@code summariesOf} 값 — 사용자 스토리라인 ID 순. 볼 수 없으면 null
	 * @return 꼭대기 제목 — 볼 수 없거나 어느 정리에도 꼭대기 글이 없으면 null
	 */
	static @Nullable String of(@Nullable List<UserStorylineSummaryTop> summaries) {
		if (summaries == null) {
			return null;
		}
		for (UserStorylineSummaryTop summary : summaries) {
			if (summary.top().title() != null) {
				return summary.top().title();
			}
		}
		return null;
	}

}
