package net.yozmnews.tag.application;

import net.yozmnews.tag.ActiveEvaluations;
import net.yozmnews.tag.ArticleEvaluations;
import net.yozmnews.tag.TagKeyLineage;

/**
 * 계보 표를 바꿔 넣은 {@link ActiveEvaluations} — 다른 모듈의 시험이 활성 버전 어긋남 · 키 이름 바꿈을 실제 구현의 대조로 만든다. 구현
 * {@link ActiveEvaluationsService} 는 패키지 비공개라 시험 쪽 이 도우미가 만든다.
 */
public final class LineageActiveEvaluations {

	private LineageActiveEvaluations() {
	}

	public static ActiveEvaluations of(ArticleEvaluations evaluations, TagKeyLineage lineage) {
		return new ActiveEvaluationsService(evaluations, lineage);
	}

}
