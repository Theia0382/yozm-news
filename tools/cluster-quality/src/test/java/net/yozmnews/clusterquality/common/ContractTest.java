package net.yozmnews.clusterquality.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

/**
 * 도구가 읽는 운영자 API 필드({@link UsedFields#FIELDS})가 저장소의 화면용 API 명세({@code api/openapi.json})에 있고 필수인지
 * 대조한다. 명세 파일 경로는 Gradle 이 시스템 속성으로 넘긴다.
 */
class ContractTest {

	static List<String> problems(Map<String, Object> spec) {
		Map<String, Object> components = Json.object(spec.getOrDefault("components", Map.of()));
		Map<String, Object> schemas = Json.object(components.getOrDefault("schemas", Map.of()));
		List<String> found = new ArrayList<>();
		UsedFields.FIELDS.forEach((schema, fields) -> {
			Map<String, Object> declared = Json.object(schemas.get(schema));
			if (declared == null) {
				found.add("스키마 " + schema + " 가 명세에 없다");
				return;
			}
			Map<String, Object> properties = Json.object(declared.getOrDefault("properties", Map.of()));
			List<Object> required = Json.array(declared.getOrDefault("required", List.of()));
			for (String name : fields) {
				if (!properties.containsKey(name)) {
					found.add(schema + "." + name + " 가 명세에 없다");
				}
				else if (!required.contains(name)) {
					found.add(schema + "." + name + " 가 필수가 아니다");
				}
			}
		});
		return found;
	}

	@Test
	void usedFieldsExistAndAreRequired() throws Exception {
		Path spec = Path.of(System.getProperty("yozmnews.openapi-spec-file"));
		assertThat(problems(Json.object(Json.read(spec)))).isEmpty();
	}

	@Test
	void missingOrOptionalFieldsAreReported() {
		// 대조 leg — 스키마 · 필드가 없거나 필수가 아니면 문제로 잡는다
		Map<String, Object> spec = Map.of("components", Map.of("schemas", Map.of("EventRowResponse",
			Map.of("properties", Map.of("id", Map.of()), "required", List.of()))));
		List<String> found = problems(spec);
		assertThat(found).contains("EventRowResponse.id 가 필수가 아니다", "스키마 EventListResponse 가 명세에 없다");
	}
}
