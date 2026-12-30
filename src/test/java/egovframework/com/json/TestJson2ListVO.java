package egovframework.com.json;

import java.io.BufferedReader;
import java.io.FileReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.egovframe.rte.fdl.cmmn.exception.BaseRuntimeException;

import lombok.extern.slf4j.Slf4j;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

@Slf4j
public class TestJson2ListVO {

	//@SuppressWarnings("unchecked")
	public static void main(String[] args) {
		/*
		String jsonStr = "["
				+ "	{"
				+ "		\"title\":\"squat1\","
				+ "		\"description\":\"this is squat1\","
				+ "		\"trainClass\":\"squat1 class\","
				+ "		\"dataSetFile\":\"/squat1.csv\""
				+ "	},"
				+ "	{"
				+ "		\"title\":\"squat2\","
				+ "		\"description\":\"this is squat2\","
				+ "		\"trainClass\":\"squat2 class\","
				+ "		\"dataSetFile\":\"/squat2.csv\""
				+ "	},"
				+ "	{"
				+ "		\"title\":\"squat3\","
				+ "		\"description\":\"this is squat3\","
				+ "		\"trainClass\":\"squat3 class\","
				+ "		\"dataSetFile\":\"/squat3.csv\""
				+ "	},"
				+ "	{"
				+ "		\"title\":\"squat4\","
				+ "		\"description\":\"this is squat34\","
				+ "		\"trainClass\":\"squat4 class\","
				+ "		\"dataSetFile\":\"/squat4.csv\""
				+ "	},"
				+ "	{"
				+ "		\"title\":\"squat5\","
				+ "		\"description\":\"this is squat5\","
				+ "		\"trainClass\":\"squat5 class\","
				+ "		\"dataSetFile\":\"/squat5.csv\""
				+ "	}"
				+ "]"
				+ "";
		*/
		
		String path = TestJson2ListVO.class.getResource("").getPath();
		JsonMapper objectMapper = JsonMapper.builderWithJackson2Defaults().build();
		try (BufferedReader reader = new BufferedReader(new FileReader(path + "list.json", StandardCharsets.UTF_8))) {
			List<DataSetInfo> readValue = objectMapper.readValue(reader,
					new TypeReference<List<DataSetInfo>>() {
					});

			for (DataSetInfo vo : readValue) {
				//MapUtils.debugPrint(System.out, "map", vo);
				log.debug(vo.getTitle());
				log.debug(vo.getDescription());
				log.debug(vo.getTrainClass());
				log.debug(vo.getDataSetFile());
			}
		} catch (JacksonException | IOException e) {
			throw new BaseRuntimeException(e);
		}
	}
}
