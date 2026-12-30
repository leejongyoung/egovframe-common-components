package egovframework.com.ext.easybatch.item;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import javax.sql.DataSource;

import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.job.JobInstance;
import org.springframework.batch.core.job.parameters.JobParameters;
import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.batch.core.scope.StepScope;
import org.springframework.batch.core.scope.context.StepSynchronizationManager;
import org.springframework.batch.core.step.StepExecution;
import org.springframework.batch.infrastructure.item.Chunk;
import org.springframework.batch.infrastructure.item.ExecutionContext;
import org.springframework.batch.infrastructure.item.ItemStream;
import org.springframework.batch.infrastructure.item.ItemStreamReader;
import org.springframework.batch.infrastructure.item.ItemWriter;
import org.springframework.beans.factory.xml.XmlBeanDefinitionReader;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseBuilder;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseType;

class EasyBatchRestartTest {

	private static final String STEP = "transfer";
	private static final String READER = STEP + ".reader";
	private static final String WRITER = STEP + ".writer";
	private static final List<String> LABELS = List.of("서울", "Jeju", "평창", "부산", "구미");

	@ParameterizedTest(name = "{0} 두 번 재시작 (XML 먼저: {1})")
	@CsvSource({"delimitedFile, false", "delimitedFile, true", "fixedLengthFile, false", "fixedLengthFile, true"})
	void restartFile(String type, boolean xmlFirst, @TempDir Path dir) throws Exception {
		Path input = dir.resolve("입력 & 원본.txt");
		Path output = dir.resolve("출력 & 결과.txt");
		var params = parameters(type)
			.addString(READER + ".resource.name", input.toString())
			.addString(WRITER + ".resource.name", output.toString())
			.addString(READER + ".field.names", "code,label")
			.addString(WRITER + ".field.names", "code,label");
		boolean fixed = type.equals("fixedLengthFile");
		if (fixed) {
			params.addString(READER + ".columns", "1-2,3-8").addString(WRITER + ".field.ranges", "2,6");
		} else {
			params.addString(READER + ".delimiter", "&").addString(WRITER + ".delimiter", "&");
		}
		var expected = new StringBuilder();
		for (int i = 0; i < LABELS.size(); i++) {
			expected.append("0").append(i + 1).append(fixed ? "%-6s".formatted(LABELS.get(i)) : "&" + LABELS.get(i))
				.append(System.lineSeparator());
		}
		Files.writeString(input, expected);

		restartTwice(params.toJobParameters(), null, xmlFirst);

		assertEquals(expected.toString(), Files.readString(output));
	}

	@ParameterizedTest(name = "JDBC 두 번 재시작 (XML 먼저: {0})")
	@ValueSource(booleans = {false, true})
	void restartJdbc(boolean xmlFirst) throws Exception {
		var db = new EmbeddedDatabaseBuilder().generateUniqueName(true).setType(EmbeddedDatabaseType.HSQL).build();
		try {
			var sql = new JdbcTemplate(db);
			sql.execute("create table source_rows(code varchar(2) primary key, label varchar(12))");
			sql.execute("create table dest_rows(seq integer generated always as identity, code varchar(2), label varchar(12))");
			for (int i = 0; i < LABELS.size(); i++) {
				sql.update("insert into source_rows values (?, ?)", "0" + (i + 1), LABELS.get(i));
			}
			sql.update("insert into source_rows values (?, ?)", "00", "제외&");
			var params = parameters("jdbcDb")
				.addString(READER + ".sql", "select code, label from source_rows where label <> ? order by code")
				.addString(READER + ".params", "제외&")
				.addString(WRITER + ".sql", "insert into dest_rows(label, code) values (?, ?)")
				.addString(WRITER + ".params", "label,code");

			restartTwice(params.toJobParameters(), db, xmlFirst);

			// 입력 코드 대신 기록 순서로 재시작 경계의 순서를 확인합니다.
			assertEquals(List.of("01서울", "02Jeju", "03평창", "04부산", "05구미"),
				sql.query("select code, label from dest_rows order by seq", (rs, i) -> rs.getString(1) + rs.getString(2)));
		} finally {
			db.shutdown();
		}
	}

	private JobParametersBuilder parameters(String type) {
		return new JobParametersBuilder().addString(READER + ".vo.type", Row.class.getName())
			.addString(READER + ".resource.type", type).addString(WRITER + ".resource.type", type);
	}

	private void restartTwice(JobParameters params, DataSource dataSource, boolean xmlFirst) throws Exception {
		var job = new JobInstance(1L, "transferJob");
		var checkpoint = new ExecutionContext();
		// 두 건씩 저장한 뒤 새 스텝과 스트림으로 같은 체크포인트에서 재개합니다.
		for (long id = 1; id <= 3; id++) {
			var step = new StepExecution(id, STEP, new JobExecution(id, job, params));
			step.setExecutionContext(checkpoint);
			StepSynchronizationManager.register(step);
			try {
				transfer(step, dataSource, id == 2 ? !xmlFirst : xmlFirst, id == 3);
			} finally {
				StepSynchronizationManager.release();
			}
		}
	}

	@SuppressWarnings("unchecked")
	private void transfer(StepExecution step, DataSource dataSource, boolean xml, boolean last) throws Exception {
		var reader = new DefaultItemReader<Row>();
		var writer = new DefaultItemWriter<Row>();
		reader.setDataSource(dataSource);
		writer.setDataSource(dataSource);
		reader.beforeStep(step);
		writer.beforeStep(step);
		if (!xml) {
			writeChunk(reader, writer, step.getExecutionContext(), last);
			return;
		}
		String beans = """
			<beans xmlns="http://www.springframework.org/schema/beans" xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
			  xsi:schemaLocation="http://www.springframework.org/schema/beans https://www.springframework.org/schema/beans/spring-beans.xsd">
			%s%s</beans>
			""".formatted(reader.xml(), writer.xml());
		try (var context = new GenericApplicationContext()) {
			if (dataSource != null) {
				context.getBeanFactory().registerSingleton("dataSource", dataSource);
			}
			context.addBeanFactoryPostProcessor(new StepScope());
			new XmlBeanDefinitionReader(context).loadBeanDefinitions(new ByteArrayResource(beans.getBytes(StandardCharsets.UTF_8)));
			context.refresh();
			writeChunk(context.getBean(READER, ItemStreamReader.class), context.getBean(WRITER, ItemWriter.class),
				step.getExecutionContext(), last);
		}
	}

	private void writeChunk(ItemStreamReader<Row> reader, ItemWriter<Row> writer, ExecutionContext checkpoint,
			boolean last) throws Exception {
		// XML의 JDBC writer는 스트림 상태가 없습니다.
		ItemStream stream = writer instanceof ItemStream s ? s : null;
		try {
			reader.open(checkpoint);
			if (stream != null) stream.open(checkpoint);
			var chunk = new Chunk<Row>();
			for (int i = 0; i < (last ? 1 : 2); i++) {
				Row row = reader.read();
				assertNotNull(row);
				chunk.add(row);
			}
			if (last) assertNull(reader.read());
			writer.write(chunk);
			reader.update(checkpoint);
			if (stream != null) stream.update(checkpoint);
		} finally {
			try {
				if (stream != null) stream.close();
			} finally {
				reader.close();
			}
		}
	}

	public static class Row {
		private String code;
		private String label;

		public String getCode() { return code; }
		public void setCode(String code) { this.code = code; }
		public String getLabel() { return label; }
		public void setLabel(String label) { this.label = label; }
	}
}
