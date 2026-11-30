package net.yozmnews.clusterquality.common;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 결과 기록(JSON) 쓰기 — 사건 묶기 · 스토리라인 측정이 함께 쓴다. 기록은 인스턴스에 묶인 데이터라 공개 저장소에 두지 않는다.
 */
public final class Records {

	/** 결과 기록을 두는 표본 디렉터리 아래 디렉터리. */
	public static final String DIRECTORY = "results";

	private static final DateTimeFormatter NAME = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").withZone(ZoneOffset.UTC);

	private Records() {
	}

	/**
	 * {@code results/<측정 시각 UTC yyyyMMdd-HHmmss>.json} 에 쓴다.
	 *
	 * @param directory 표본 디렉터리
	 * @param measuredAt 측정 시각(파일 이름)
	 * @param record 기록
	 * @return 쓴 파일
	 * @throws LabelError 같은 이름의 기록이 이미 있다 — 덮지 않는다
	 */
	public static Path write(Path directory, Instant measuredAt, Map<String, Object> record) throws LabelError {
		Path results = directory.resolve(DIRECTORY);
		try {
			Files.createDirectories(results);
		}
		catch (IOException error) {
			throw new UncheckedIOException(error);
		}
		Path path = results.resolve(NAME.format(measuredAt) + ".json");
		DataFiles.writeNew(path, Json.write(record));
		return path;
	}

	/**
	 * 사건 배정 기준의 기록 모양 — 결과 기록과 스토리라인 결과 파일의 {@code meta.eventCriteria} 가 함께 쓴다.
	 *
	 * @param criteria 배정 기준
	 * @return {@code windowSeconds} · {@code upper} · {@code lower} · {@code store} · {@code probability}
	 */
	public static Map<String, Object> assignmentJson(AdminApi.AssignmentCriteria criteria) {
		Map<String, Object> json = new LinkedHashMap<>();
		json.put("windowSeconds", criteria.windowSeconds());
		json.put("upper", JsonNumbers.of(criteria.upper()));
		json.put("lower", JsonNumbers.of(criteria.lower()));
		json.put("store", JsonNumbers.of(criteria.store()));
		json.put("probability", JsonNumbers.of(criteria.probability()));
		return json;
	}
}
