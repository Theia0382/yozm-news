package net.yozmnews.clusterquality.storyline;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.yozmnews.clusterquality.common.DataFiles;
import net.yozmnews.clusterquality.common.Json;
import net.yozmnews.clusterquality.common.LabelError;
import net.yozmnews.clusterquality.common.PythonRepr;
import net.yozmnews.clusterquality.common.Sample;

/**
 * 스토리라인 표본의 {@code sample.json} — 기간 · 시간대 · 라벨 기준 버전, 시트를 만든 고정 덤프와 그 덤프를 만든 계보 덤프.
 * 라벨은 고정 덤프의 사건에 붙인다 — 사건 ID 는 그 덤프에서만 뜻이 있다.
 *
 * @param period 기간 · 시간대 · 버전({@link #LABEL_RULE_VERSION})
 * @param dump 평가 인스턴스가 되살린 고정 덤프
 * @param lineage 고정 덤프를 만든 계보 덤프
 */
public record StorylineSample(Sample period, Snapshot dump, Snapshot lineage) {

	/** 운영 안내 "라벨 기준"의 버전 — 운영 안내의 절 제목과 같아야 한다({@code LabelRuleTest} 가 대조한다). */
	public static final int LABEL_RULE_VERSION = 1;

	/** {@code sample.json} 의 {@code kind} — 사건 묶기 표본과 섞이지 않게 한다. */
	public static final String KIND = "storyline";

	/**
	 * 덤프 파일의 이름과 sha256.
	 *
	 * @param name 파일 이름
	 * @param sha256 소문자 16진
	 */
	public record Snapshot(String name, String sha256) {

		Map<String, Object> toJson() {
			Map<String, Object> json = new LinkedHashMap<>();
			json.put("name", name);
			json.put("sha256", sha256);
			return json;
		}
	}

	/**
	 * {@code sample.json} 의 칸.
	 *
	 * @return {@code kind} · 기간 칸 · {@code dump} · {@code lineage}
	 */
	public Map<String, Object> toJson() {
		Map<String, Object> json = new LinkedHashMap<>();
		json.put("kind", KIND);
		json.putAll(period.toJson());
		json.put("dump", dump.toJson());
		json.put("lineage", lineage.toJson());
		return json;
	}

	/**
	 * 새 표본 — 기간 · 시간대를 검증하고 두 덤프 파일의 sha256 을 센다.
	 *
	 * @param start 시작일
	 * @param end 종료일
	 * @param zone 시간대
	 * @param dump 고정 덤프 파일
	 * @param lineage 계보 덤프 파일
	 * @return 표본
	 * @throws LabelError 기간 · 시간대가 틀렸거나 덤프 파일이 없다
	 */
	public static StorylineSample create(LocalDate start, LocalDate end, String zone, Path dump, Path lineage)
		throws LabelError {
		Sample period = Sample.create(start, end, zone, LABEL_RULE_VERSION);
		List<String> problems = new ArrayList<>();
		for (Path path : List.of(dump, lineage)) {
			if (!Files.isRegularFile(path)) {
				problems.add("덤프 파일 " + path + " 가 없다");
			}
		}
		if (!problems.isEmpty()) {
			throw new LabelError(problems);
		}
		return new StorylineSample(period, new Snapshot(dump.getFileName().toString(), DataFiles.sha256(dump)),
			new Snapshot(lineage.getFileName().toString(), DataFiles.sha256(lineage)));
	}

	/**
	 * {@code kind} 를 먼저 본다 — 사건 묶기 표본이면 버전과 상관없이 멈춘다. 기간 · 시간대 · 버전은 {@link Sample#read} 가
	 * 읽고(없거나 읽을 수 없는 파일도 그쪽이 알린다), 두 덤프 표지를 본다.
	 *
	 * @param directory 표본 디렉터리
	 * @return 표본
	 * @throws LabelError 스토리라인 표본이 아니거나 읽을 수 없다
	 */
	public static StorylineSample read(Path directory) throws LabelError {
		Path path = directory.resolve(Sample.FILE);
		Map<String, Object> raw;
		try {
			raw = Json.object(Json.read(path));
		}
		catch (IOException | Json.MalformedException error) {
			raw = null;
		}
		if (raw != null && !KIND.equals(raw.get("kind"))) {
			throw new LabelError(path + ": 흐름 품질의 표본이 아니다(kind " + PythonRepr.of(raw.get("kind"))
				+ ") — 사건 묶기 표본은 cluster-quality event 로 잰다");
		}
		Sample period = Sample.read(directory, LABEL_RULE_VERSION);
		List<Snapshot> snapshots = new ArrayList<>();
		for (String key : List.of("dump", "lineage")) {
			Map<String, Object> snapshot = Json.object(raw.get(key));
			if (snapshot == null || !(snapshot.get("name") instanceof String name)
				|| !(snapshot.get("sha256") instanceof String sha256)) {
				throw new LabelError(path + ": 읽을 수 없다 — " + key + " 의 name · sha256 이 없다");
			}
			snapshots.add(new Snapshot(name, sha256));
		}
		return new StorylineSample(period, snapshots.get(0), snapshots.get(1));
	}

	/**
	 * {@code sample.json} 을 쓴다.
	 *
	 * @param directory 표본 디렉터리
	 * @throws LabelError 이미 있다 — 덮지 않는다
	 */
	public void write(Path directory) throws LabelError {
		Sample.write(directory, toJson());
	}
}
