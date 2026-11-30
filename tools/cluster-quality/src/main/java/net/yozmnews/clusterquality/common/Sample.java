package net.yozmnews.clusterquality.common;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * {@code sample.json} — 표본의 기간(시작 · 끝 포함, 날짜는 {@code zone} 의 날짜)과 라벨 기준 버전.
 *
 * @param labelRule 라벨 기준 버전
 * @param start 시작일(포함)
 * @param end 종료일(포함)
 * @param zone 날짜를 해석할 시간대(IANA ID)
 */
public record Sample(int labelRule, LocalDate start, LocalDate end, String zone) {

	/** 표본 파일 이름 — 사건 묶기 · 스토리라인 표본이 함께 쓴다. */
	public static final String FILE = "sample.json";

	/**
	 * 표본의 날짜들.
	 *
	 * @return 시작일부터 종료일까지 하루씩
	 */
	public List<LocalDate> days() {
		List<LocalDate> days = new ArrayList<>();
		for (LocalDate day = start; !day.isAfter(end); day = day.plusDays(1)) {
			days.add(day);
		}
		return days;
	}

	/**
	 * 시각을 표본 시간대의 날짜로 옮긴다.
	 *
	 * @param instant 시각
	 * @return 그 시각의 표본 시간대 날짜
	 */
	public LocalDate dayOf(Instant instant) {
		return instant.atZone(zoneId()).toLocalDate();
	}

	/**
	 * 표본 시간대.
	 *
	 * @return {@code zone} 의 {@link ZoneId}
	 */
	public ZoneId zoneId() {
		return ZoneId.of(zone);
	}

	/**
	 * {@code sample.json} 의 칸 — 다른 표본 파일이 앞에 칸을 더해 쓴다.
	 *
	 * @return {@code labelRule} · {@code start} · {@code end} · {@code zone}
	 */
	public Map<String, Object> toJson() {
		Map<String, Object> json = new LinkedHashMap<>();
		json.put("labelRule", labelRule);
		json.put("start", start.toString());
		json.put("end", end.toString());
		json.put("zone", zone);
		return json;
	}

	/**
	 * 시간대가 IANA 시간대 ID 인가 — 오프셋(+09:00) · 접두 오프셋(UTC+9)은 받지 않는다.
	 *
	 * @param zone 시간대 이름
	 * @return 아는 IANA ID 이면 참
	 */
	public static boolean knownZone(String zone) {
		return ZoneId.getAvailableZoneIds().contains(zone);
	}

	/**
	 * 새 표본을 정한다.
	 *
	 * @param start 시작일
	 * @param end 종료일
	 * @param zone 시간대
	 * @param labelRule 라벨 기준 버전
	 * @return 표본
	 * @throws LabelError 시작이 끝보다 늦거나 시간대를 모른다
	 */
	public static Sample create(LocalDate start, LocalDate end, String zone, int labelRule) throws LabelError {
		List<String> problems = new ArrayList<>();
		if (start.isAfter(end)) {
			problems.add("시작일 " + start + " 이 종료일 " + end + " 보다 늦다");
		}
		if (!knownZone(zone)) {
			problems.add("모르는 시간대: " + zone);
		}
		if (!problems.isEmpty()) {
			throw new LabelError(problems);
		}
		return new Sample(labelRule, start, end, zone);
	}

	/**
	 * {@code sample.json} 의 기간 · 시간대 · 버전을 읽는다.
	 *
	 * @param directory 표본 디렉터리
	 * @param labelRule 이 도구의 라벨 기준 버전
	 * @return 표본
	 * @throws LabelError 파일이 없거나 · 읽을 수 없거나 · 시작이 끝보다 늦거나 · 버전이 다르다
	 */
	public static Sample read(Path directory, int labelRule) throws LabelError {
		Path path = directory.resolve(FILE);
		if (!Files.isRegularFile(path)) {
			throw new LabelError(path + " 가 없다 — sheet 로 먼저 만든다");
		}
		Sample sample;
		try {
			Map<String, Object> raw = Json.object(Json.read(path));
			if (raw == null) {
				throw new IllegalArgumentException("JSON 객체가 아니다");
			}
			Long rule = Json.integer(raw.get("labelRule"));
			if (rule == null) {
				throw new IllegalArgumentException("labelRule 이 정수가 아니다");
			}
			sample = new Sample(Math.toIntExact(rule), LocalDate.parse(text(raw, "start")),
				LocalDate.parse(text(raw, "end")), text(raw, "zone"));
			if (!knownZone(sample.zone())) {
				throw new IllegalArgumentException("모르는 시간대: " + sample.zone());
			}
		}
		catch (IOException | Json.MalformedException | IllegalArgumentException | ArithmeticException
			| DateTimeParseException error) {
			throw new LabelError(path + ": 읽을 수 없다 — " + error.getMessage());
		}
		if (sample.start().isAfter(sample.end())) {
			throw new LabelError(path + ": 시작일이 종료일보다 늦다");
		}
		if (sample.labelRule() != labelRule) {
			throw new LabelError(path + ": 라벨 기준 버전 " + sample.labelRule() + " 로 만든 표본이다 — 이 도구는 버전 "
				+ labelRule + " 이다");
		}
		return sample;
	}

	private static String text(Map<String, Object> raw, String key) {
		if (!(raw.get(key) instanceof String value)) {
			throw new IllegalArgumentException(key + " 가 문자열이 아니다");
		}
		return value;
	}

	/**
	 * {@code sample.json} 을 쓴다.
	 *
	 * @param directory 표본 디렉터리
	 * @param json 쓸 칸({@link #toJson} 이나 거기에 칸을 더한 것)
	 * @throws LabelError 이미 있다 — 덮지 않는다
	 */
	public static void write(Path directory, Map<String, Object> json) throws LabelError {
		DataFiles.writeNew(directory.resolve(FILE), Json.write(json));
	}
}
