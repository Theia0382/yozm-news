package net.yozmnews.clusterquality.storyline;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import net.yozmnews.clusterquality.common.AdminApi;
import net.yozmnews.clusterquality.common.AdminApi.AskedPair;
import net.yozmnews.clusterquality.common.AdminApi.RelationJudgement;
import net.yozmnews.clusterquality.common.AdminApi.StorylineDetail;
import net.yozmnews.clusterquality.common.CodePoints;
import net.yozmnews.clusterquality.common.DataFiles;
import net.yozmnews.clusterquality.common.Instants;
import net.yozmnews.clusterquality.common.Json;
import net.yozmnews.clusterquality.common.LabelError;

/**
 * 덤프 인스턴스의 스토리라인을 결과 파일 · 물은 쌍 파일로 — 운영자 API 를 읽는 일은 명령이 하고, 여기서는 읽은 값을 두 파일의
 * 모양으로 조립하기만 한다.
 *
 * @param result 결과 파일(형식 {@value Result#FORMAT})
 * @param pairs 물은 쌍 — 쌍마다 하나, (작은 쪽, 큰 쪽) 순
 * @param dropped 직접 기사가 하나도 남지 않아 내지 않은 스토리라인 수
 * @param unread 확률이 없는 쌍 수 — 원본이 없거나 지워졌거나 읽지 못했다
 */
record Export(Map<String, Object> result, List<Map<String, Object>> pairs, int dropped, int unread) {

	/**
	 * 두 파일을 조립한다.
	 *
	 * @param sample 표본
	 * @param details 목록 순서의 스토리라인 상세(남는 스토리라인마다 하나)
	 * @param eventArticles 직접 사건마다 배정 기사 ID
	 * @param big 표본의 날마다 그날의 큰 스토리라인 ID
	 * @param method 방법 이름
	 * @param embeddingModel 임베딩 방식 · 모델
	 * @param createdAt 만든 시각
	 * @param eventCriteria 사건 배정 기준
	 * @param linking 잇기 기준
	 * @param relation 관계 기준
	 * @param eventModels 사건 판정 기록의 모델 버전
	 * @return 조립한 값
	 */
	static Export build(StorylineSample sample, List<StorylineDetail> details, Map<Long, List<Long>> eventArticles,
		Map<LocalDate, List<Long>> big, String method, String embeddingModel, Instant createdAt,
		Map<String, Object> eventCriteria, Map<String, Object> linking, Map<String, Object> relation,
		Set<String> eventModels) {
		List<Object> storylines = new ArrayList<>();
		Set<Long> exported = new HashSet<>();
		int dropped = 0;
		for (StorylineDetail detail : details) {
			Set<Long> articles = new TreeSet<>();
			detail.directEvents().forEach(event -> articles.addAll(eventArticles.getOrDefault(event, List.of())));
			if (articles.isEmpty()) {
				dropped++;
				continue;
			}
			Map<String, Object> row = new LinkedHashMap<>();
			row.put("id", Long.toString(detail.storylineId()));
			row.put("articles", List.copyOf(articles));
			storylines.add(row);
			exported.add(detail.storylineId());
		}
		List<StorylineDetail> kept = details.stream().filter(detail -> exported.contains(detail.storylineId())).toList();
		List<Object> relations = new ArrayList<>();
		List<RelationJudgement> judgements = new ArrayList<>();
		Set<List<Object>> seen = new HashSet<>();
		for (StorylineDetail detail : kept) {
			for (AdminApi.StorylineRelation link : detail.relations()) {
				List<Object> key = List.of(link.source(), link.target(), link.kind());
				if (seen.contains(key) || !exported.contains(link.source()) || !exported.contains(link.target())) {
					continue;
				}
				seen.add(key);
				Map<String, Object> row = new LinkedHashMap<>();
				row.put("source", Long.toString(link.source()));
				row.put("target", Long.toString(link.target()));
				row.put("kind", link.kind());
				relations.add(row);
				if (link.judgement() != null) {
					judgements.add(link.judgement());
				}
			}
		}
		List<Object> marks = new ArrayList<>();
		new TreeMap<>(big).forEach((day, ids) -> ids.stream().filter(exported::contains).forEach(storyline -> {
			Map<String, Object> mark = new LinkedHashMap<>();
			mark.put("storyline", Long.toString(storyline));
			mark.put("day", day.toString());
			marks.add(mark);
		}));
		List<Map<String, Object>> pairs = pairs(kept);
		// 판정 모델은 내보낸 관계 · 물은 쌍의 원본에 적힌 버전이다 — 내보내지 않은 스토리라인과의 관계는 세지 않는다
		kept.forEach(detail -> detail.asked().stream().filter(pair -> pair.judgement() != null)
			.forEach(pair -> judgements.add(pair.judgement())));
		Set<String> models = new TreeSet<>(CodePoints.ORDER);
		models.addAll(eventModels);
		judgements.forEach(judgement -> models.add(judgement.modelVersion()));
		Map<String, Object> meta = new LinkedHashMap<>();
		meta.put("lineage", sample.lineage().sha256());
		meta.put("dump", sample.dump().sha256());
		meta.put("method", method);
		meta.put("createdAt", Instants.format(createdAt.truncatedTo(ChronoUnit.SECONDS)));
		meta.put("eventCriteria", eventCriteria);
		meta.put("embeddingModel", embeddingModel);
		meta.put("judgementModels", List.copyOf(models));
		Map<String, Object> criteria = new LinkedHashMap<>();
		criteria.put("linking", linking);
		criteria.put("relation", relation);
		meta.put("linking", criteria);
		Map<String, Object> result = new LinkedHashMap<>();
		result.put("format", Result.FORMAT);
		result.put("meta", meta);
		result.put("storylines", storylines);
		result.put("relations", relations);
		result.put("big", marks);
		int unread = (int) pairs.stream().filter(pair -> !AdminApi.READ.equals(pair.get("reading"))).count();
		return new Export(result, pairs, dropped, unread);
	}

	/**
	 * 두 파일 가운데 하나라도 있으면 아무것도 쓰지 않고 멈춘다.
	 *
	 * @param resultPath 결과 파일
	 * @param pairsPath 물은 쌍 파일
	 * @throws LabelError 이미 있다 — 덮지 않는다
	 */
	void write(Path resultPath, Path pairsPath) throws LabelError {
		List<String> existing = new ArrayList<>();
		for (Path path : List.of(resultPath, pairsPath)) {
			if (Files.exists(path)) {
				existing.add(path + " 가 이미 있다 — 덮지 않는다");
			}
		}
		if (!existing.isEmpty()) {
			throw new LabelError(existing);
		}
		DataFiles.writeNew(resultPath, Json.write(result));
		DataFiles.writeNew(pairsPath, Json.write(Map.of("pairs", pairs)));
	}

	private static List<Map<String, Object>> pairs(List<StorylineDetail> details) {
		Map<List<Long>, Map<String, Object>> rows = new TreeMap<>((left, right) -> {
			int first = Long.compare(left.get(0), right.get(0));
			return first != 0 ? first : Long.compare(left.get(1), right.get(1));
		});
		for (StorylineDetail detail : details) {
			for (AskedPair pair : detail.asked()) {
				long low = Math.min(detail.storylineId(), pair.other());
				long high = Math.max(detail.storylineId(), pair.other());
				rows.putIfAbsent(List.of(low, high), pairRow(low, high, pair));
			}
		}
		return List.copyOf(rows.values());
	}

	private static Map<String, Object> pairRow(long low, long high, AskedPair pair) {
		RelationJudgement judgement = pair.judgement();
		boolean read = judgement != null && AdminApi.READ.equals(judgement.reading());
		Map<String, Object> row = new LinkedHashMap<>();
		row.put("low", low);
		row.put("high", high);
		row.put("smallerEvents", pair.smallerEvents());
		row.put("outcome", pair.outcome());
		row.put("askedAt", Instants.format(pair.askedAt()));
		row.put("judgementId", pair.judgementId());
		row.put("reading", judgement == null ? null : judgement.reading());
		row.put("first", judgement == null ? null : judgement.first());
		row.put("second", judgement == null ? null : judgement.second());
		Map<String, Object> probabilities = new LinkedHashMap<>();
		for (int index = 0; index < AdminApi.ANSWERS.size(); index++) {
			BigDecimal probability = read && judgement.probabilities() != null ? judgement.probabilities().get(index) : null;
			probabilities.put(AdminApi.ANSWERS.get(index), probability);
		}
		row.put("probabilities", probabilities);
		row.put("firstOneMatter", read ? judgement.firstOneMatter() : null);
		row.put("secondOneMatter", read ? judgement.secondOneMatter() : null);
		return row;
	}
}
