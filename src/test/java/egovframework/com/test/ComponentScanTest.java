package egovframework.com.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.sql.SQLException;

import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.ComponentScan.Filter;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.ImportResource;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit.jupiter.SpringExtension;

import egovframework.com.cmm.ComDefaultCodeVO;
import egovframework.com.cmm.config.EgovConfigCryptoTest;
import egovframework.com.cmm.service.impl.CmmUseDAO;
import lombok.extern.slf4j.Slf4j;

@Configuration
@ImportResource({ "classpath*:/egovframework/spring/com/test-context-dao.xml", })
@Import(EgovConfigCryptoTest.class)
@ComponentScan(useDefaultFilters = false, basePackages = { "egovframework.com.cmm.service.impl", }, includeFilters = {
		@Filter(type = FilterType.ASSIGNABLE_TYPE, classes = { CmmUseDAO.class, }) })

@Slf4j
@ExtendWith(SpringExtension.class)
@ContextConfiguration(classes = { ComponentScanTest.class, })
@ActiveProfiles(value = "dummy", resolver = DatabaseProfiles.class)
class ComponentScanTest {

	@Autowired
	private ApplicationContext context;

	@Autowired
	private CmmUseDAO dao;

	@Test
	void test() throws SQLException {
		var configuration = context.getBean(SqlSessionFactory.class).getConfiguration();
		var resource = configuration.getMappedStatement("CmmUseDAO.selectCmmCodeDetail").getResource();
		String db = System.getProperty("egov.test.db", "mysql");
		assertTrue(resource.contains("EgovCmmUse_SQL_" + db + ".xml"), resource);
		try (var connection = configuration.getEnvironment().getDataSource().getConnection()) {
			var metadata = connection.getMetaData();
			String product = switch (db) {
				case "postgres" -> "PostgreSQL";
				case "maria" -> "MariaDB";
				default -> "MySQL";
			};
			assertEquals(product, metadata.getDatabaseProductName());
			log.info("Common JDBC: {} {}, mapper: {}", metadata.getDatabaseProductName(),
					metadata.getDatabaseProductVersion(), resource);
		}
		ComDefaultCodeVO vo = new ComDefaultCodeVO();
		vo.setCodeId("COM001");
		dao.selectCmmCodeDetail(vo);
	}

}