package net.yozmnews.clusterquality.storyline;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.yozmnews.clusterquality.common.Instants;
import net.yozmnews.clusterquality.storyline.StorylineMetrics.BCubedEstimate;
import net.yozmnews.clusterquality.storyline.StorylineMetrics.BigScore;
import net.yozmnews.clusterquality.storyline.StorylineMetrics.MatchSummary;
import net.yozmnews.clusterquality.storyline.StorylineMetrics.Rate;
import net.yozmnews.clusterquality.storyline.StorylineMetrics.RelationScores;
import net.yozmnews.clusterquality.storyline.StorylineMetrics.View;

/**
 * 스토리라인 측정의 결과 기록(JSON) — 형식은 운영 안내가 설명한다. 기록은 인스턴스에 묶인 데이터라 공개 저장소에 두지 않는다.
 */
final class StorylineRecord {

	/** 결과 기록 형식 버전. */
	static final int FORMAT = 3;

	private StorylineRecord() {
	}

	/**
	 * 보기 하나의 겹치는 군집 지표 — 확장 B-cubed 는 사건 가중(주) · 기사 가중(보조), 대응 · 먼 쌍은 사건 가중.
	 *
	 * @param event 사건 가중 확장 B-cubed
	 * @param article 기사 가중 확장 B-cubed
	 * @param matches 정답 스토리라인별 대응
	 * @param farPairs 먼 쌍 재현율
	 */
	record ViewMetrics(BCubedEstimate event, BCubedEstimate article, MatchSummary matches, Rate farPairs) {
	}

	/**
	 * 기록을 조립한다. 정답 큰 표시가 없는 표본이면 {@code metrics.big} 이 {@code null} 이다.
	 *
	 * @param sample 표본
	 * @param digests 파일 이름 → sha256
	 * @param resultMeta 결과 파일의 meta
	 * @param runKind 실행 종류
	 * @param counts 건수
	 * @param views 보기마다 지표
	 * @param relations 관계 점수
	 * @param big 큰 화제 점수 또는 {@code null}
	 * @param notes 메모
	 * @param measuredAt 측정 시각
	 * @return 기록
	 */
	static Map<String, Object> build(StorylineSample sample, Map<String, String> digests, Map<String, Object> resultMeta,
		Result.RunKind runKind, Map<String, Object> counts, Map<View, ViewMetrics> views, RelationScores relations,
		BigScore big, Map<String, String> notes, Instant measuredAt) {
		Map<String, Object> record = new LinkedHashMap<>();
		record.put("format", FORMAT);
		record.put("measuredAt", Instants.format(measuredAt.truncatedTo(ChronoUnit.SECONDS)));
		Map<String, Object> sampleJson = new LinkedHashMap<>();
		sampleJson.put("start", sample.period().start().toString());
		sampleJson.put("end", sample.period().end().toString());
		sampleJson.put("zone", sample.period().zone());
		sampleJson.put("labelRule", sample.period().labelRule());
		sampleJson.put("dump", sample.dump().toJson());
		sampleJson.put("lineage", sample.lineage().toJson());
		record.put("sample", sampleJson);
		record.put("files", new LinkedHashMap<>(digests));
		Map<String, Object> result = new LinkedHashMap<>();
		result.put("meta", resultMeta);
		result.put("runKind", runKind.name());
		record.put("result", result);
		record.put("counts", counts);
		Map<String, Object> metrics = new LinkedHashMap<>();
		Map<String, Object> viewJson = new LinkedHashMap<>();
		for (View view : View.values()) {
			viewJson.put(view.name(), view(views.get(view)));
		}
		metrics.put("views", viewJson);
		Map<String, Object> relationJson = new LinkedHashMap<>();
		relationJson.put("judged", relations.judged());
		relationJson.put("correct", relations.correct());
		relationJson.put("unmapped", relations.unmapped());
		relationJson.put("sameGold", relations.sameGold());
		relationJson.put("precision", relations.precision());
		relationJson.put("gold", relations.gold());
		relationJson.put("found", relations.found());
		relationJson.put("recall", relations.recall());
		metrics.put("relations", relationJson);
		metrics.put("big", big == null ? null : big(big));
		record.put("metrics", metrics);
		Map<String, Object> settings = new LinkedHashMap<>();
		settings.put("farPairDays", StorylineMetrics.FAR_PAIR_DAYS);
		settings.put("matchFloor", StorylineMetrics.matchFloor());
		settings.put("bootstrapRounds", StorylineMetrics.BOOTSTRAP_ROUNDS);
		settings.put("bootstrapSeed", StorylineMetrics.BOOTSTRAP_SEED);
		record.put("settings", settings);
		record.put("notes", new LinkedHashMap<>(notes));
		return record;
	}

	private static Map<String, Object> big(BigScore big) {
		Map<String, Object> json = new LinkedHashMap<>();
		json.put("judged", big.judged());
		json.put("correct", big.correct());
		json.put("outside", big.outside());
		json.put("precision", big.precision());
		json.put("interval", big.low() == null ? null : List.of(big.low(), big.high()));
		json.put("found", big.found());
		json.put("gold", big.gold());
		json.put("recall", big.recall());
		Map<String, Object> byDay = new LinkedHashMap<>();
		big.byDay().entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry -> {
			Map<String, Object> counts = new LinkedHashMap<>();
			counts.put("system", entry.getValue()[0]);
			counts.put("gold", entry.getValue()[1]);
			byDay.put(entry.getKey().toString(), counts);
		});
		json.put("byDay", byDay);
		return json;
	}

	private static Map<String, Object> view(ViewMetrics metrics) {
		Map<String, Object> json = new LinkedHashMap<>();
		Map<String, Object> bcubed = new LinkedHashMap<>();
		bcubed.put("event", bcubed(metrics.event()));
		bcubed.put("article", bcubed(metrics.article()));
		json.put("bCubed", bcubed);
		Map<String, Object> matches = new LinkedHashMap<>();
		matches.put("storylines", metrics.matches().scores().size());
		double[] mean = metrics.matches().mean();
		double[] minimum = metrics.matches().minimum();
		matches.put("mean", mean == null ? null : triple(mean));
		matches.put("min", minimum == null ? null : triple(minimum));
		json.put("matches", matches);
		Map<String, Object> farPairs = new LinkedHashMap<>();
		farPairs.put("recall", metrics.farPairs().rate());
		farPairs.put("pairs", metrics.farPairs().pairs());
		json.put("farPairs", farPairs);
		return json;
	}

	private static Map<String, Object> bcubed(BCubedEstimate estimate) {
		Map<String, Object> json = new LinkedHashMap<>();
		json.put("precision", estimate.precision());
		json.put("recall", estimate.recall());
		json.put("f1", estimate.f1());
		Map<String, Object> interval = new LinkedHashMap<>();
		interval.put("precision", bounds(estimate.precisionInterval()));
		interval.put("recall", bounds(estimate.recallInterval()));
		interval.put("f1", bounds(estimate.f1Interval()));
		json.put("interval", interval);
		return json;
	}

	private static List<Double> bounds(StorylineMetrics.Interval interval) {
		List<Double> bounds = new ArrayList<>();
		bounds.add(interval.low());
		bounds.add(interval.high());
		return bounds;
	}

	private static Map<String, Object> triple(double[] values) {
		Map<String, Object> json = new LinkedHashMap<>();
		json.put("precision", values[0]);
		json.put("recall", values[1]);
		json.put("f1", values[2]);
		return json;
	}
}
