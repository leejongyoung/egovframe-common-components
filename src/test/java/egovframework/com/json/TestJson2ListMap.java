package egovframework.com.json;

import java.util.List;
import java.util.Map;

import org.apache.commons.collections.MapUtils;
import org.egovframe.rte.fdl.cmmn.exception.BaseRuntimeException;

import lombok.extern.slf4j.Slf4j;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

@Slf4j
public class TestJson2ListMap {

	@SuppressWarnings("unchecked")
	public static void main(String[] args) {
		String jsonStr = "[{\"name\":\"김씨\", \"friends\":[\"a\", \"b\"]},{\"name\":\"최씨\", \"friends\":[\"c\", \"d\"]}]";

		JsonMapper objectMapper = JsonMapper.builderWithJackson2Defaults().build();
		try {
			List<Map<String, Object>> readValue = objectMapper.readValue(jsonStr,
					new TypeReference<List<Map<String, Object>>>() {
					});

			for (Map<String, Object> map : readValue) {
				MapUtils.debugPrint(System.out, "map", map);
				List<String> friends = (List<String>) map.get("friends");
				for (String friend : friends) {
					log.debug(friend);
				}
			}
		} catch (JacksonException e) {
			throw new BaseRuntimeException(e);
		}
	}
}
