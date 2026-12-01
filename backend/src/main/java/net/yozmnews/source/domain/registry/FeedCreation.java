package net.yozmnews.source.domain.registry;

import java.time.Instant;

import net.yozmnews.source.SourceId;
import net.yozmnews.source.domain.profile.FeedKey;

/**
 * 피드 행 만들기 — 피드 행은 "없으면 넣기"로만 만든다. 구현은 {@code adapter/out/persistence} 의 {@code JdbcFeedCreation}.
 * docs/specs/source.md §4 · source-R64
 */
public interface FeedCreation {

	/**
	 * 꺼진 피드 행을 만든다.
	 * @return 만든 행 수 — 같은 소스에 같은 피드 키가 이미 있으면 0
	 */
	int insertIfAbsent(SourceId source, FeedKey key, Instant createdAt);

}
