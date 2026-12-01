package net.yozmnews.source.domain.registry;

import java.util.List;
import java.util.Optional;

import org.springframework.data.repository.CrudRepository;

/**
 * 피드 저장소 — docs/specs/source.md §4 · source-R2 · source-R3. 피드 행은 {@link FeedCreation} 이 만든다
 */
public interface FeedRepository extends CrudRepository<Feed, Long> {

	List<Feed> findAllBySourceId(long sourceId);

	Optional<Feed> findBySourceIdAndFeedKey(long sourceId, String feedKey);

}
