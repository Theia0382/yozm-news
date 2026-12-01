package net.yozmnews.tag.domain.tagset;

import net.yozmnews.tag.TagSetId;

/**
 * 태그 체계의 활성 전환 — 전환을 줄 세우는 표 잠금 두 모드와, 활성 읽기 · 끄기. 구현은 {@code adapter/out/persistence} 의
 * {@code JdbcTagSetActivation}. docs/specs/tag.md §4 · tag-R41 · tag-R65 · tag-R96 · tag-R116 · tag-R117 · tag-R159
 * <p>
 * 표 잠금은 두 모드다 — 적재 · 활성화는 {@link #lockForChange()}, 회차의 결과 쓰기 · 태그 기준 · 저장 기준 변경은
 * {@link #lockAgainstChange()}. 뒤 모드끼리는 서로 막지 않고, 앞 모드와는 서로 막는다. 행 잠금({@code FOR SHARE})을 쓰지 않는 것은,
 * READ COMMITTED 에서 전환을 기다린 문장이 다시 평가할 때 끈 옛 행만 보고 새 활성 행은 보지 못하기 때문이다.
 */
public interface TagSetActivation {

	/** 첫 기동 적재 · 활성화의 표 잠금 — 자기 자신 · {@link #lockAgainstChange()} 와 충돌하는 모드. 트랜잭션 안에서 부른다 */
	void lockForChange();

	/** 회차의 결과 쓰기 · 태그 기준 · 저장 기준 변경의 표 잠금 — 서로는 막지 않고 {@link #lockForChange()} 와 충돌한다 */
	void lockAgainstChange();

	/**
	 * 그 버전이 활성인가.
	 * @throws org.springframework.dao.EmptyResultDataAccessException 없는 버전일 때 — 부르는 쪽의 결함이다
	 */
	boolean isActive(TagSetId version);

	/**
	 * 활성인 그 버전을 끈다 — 조건부 갱신이라 aggregate 를 다시 저장하지 않는다.
	 * @return 껐으면 참 — 이미 꺼졌거나 없으면 거짓
	 */
	boolean deactivate(TagSetId version);

}
