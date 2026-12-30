package egovframework.com.test;

import org.springframework.test.context.support.DefaultActiveProfilesResolver;
import org.springframework.util.StringUtils;

/** 테스트용 globals.properties의 매퍼 선택과 같은 값으로 데이터 소스를 선택합니다. */
public class DatabaseProfiles extends DefaultActiveProfilesResolver {
	@Override
	public String[] resolve(Class<?> testClass) {
		return StringUtils.addStringToArray(super.resolve(testClass), System.getProperty("egov.test.db", "mysql"));
	}
}
