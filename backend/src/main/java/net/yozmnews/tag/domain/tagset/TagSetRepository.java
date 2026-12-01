package net.yozmnews.tag.domain.tagset;

import java.util.List;
import java.util.Optional;

import org.springframework.data.repository.CrudRepository;

/**
 * 태그 체계 버전 저장소 — docs/specs/tag.md §4 · tag-R2 · tag-R3 · tag-R16. 활성 전환의 표 잠금 · 활성 읽기 · 끄기는
 * {@link TagSetActivation} 이 한다.
 */
public interface TagSetRepository extends CrudRepository<TagSet, Long> {

	/** 활성 버전 — 많아야 하나다(DB 제약) */
	Optional<TagSet> findByActiveTrue();

	/** 버전 목록 — 번호가 큰 것부터 */
	List<TagSet> findAllByOrderByNumberDesc();

	/** 그 번호부터의 버전 — 번호 순 */
	List<TagSet> findByNumberGreaterThanEqualOrderByNumber(int number);

}
