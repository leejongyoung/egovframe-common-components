package egovframework.com.ext.easybatch.item;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.Parameter;
import org.junit.jupiter.params.ParameterizedClass;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.job.JobInstance;
import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.batch.core.scope.StepScope;
import org.springframework.batch.core.scope.context.StepSynchronizationManager;
import org.springframework.batch.core.step.StepExecution;
import org.springframework.batch.infrastructure.item.Chunk;
import org.springframework.batch.infrastructure.item.ExecutionContext;
import org.springframework.batch.infrastructure.item.ItemStreamException;
import org.springframework.batch.infrastructure.item.ItemStreamReader;
import org.springframework.batch.infrastructure.item.ItemStreamWriter;
import org.springframework.beans.factory.xml.XmlBeanDefinitionReader;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.core.io.ByteArrayResource;

/** 직접 구성과 생성 XML 모두 이전 실행의 체크포인트를 이어서 사용해야 한다. */
@ParameterizedClass(name = "생성 XML 사용: {0}")
@ValueSource(booleans = { false, true })
class EasyBatchCheckpointTest {

	private static final String FIRST = "서울" + System.lineSeparator();
	private static final String ORIGINAL = FIRST + "미확정";
	private static final long OFFSET = FIRST.getBytes(UTF_8).length;

	@Parameter
	boolean xml;

	private final ExecutionContext checkpoint = new ExecutionContext();
	private Path output;
	private ItemStreamReader<Row> reader;
	private ItemStreamWriter<Row> writer;
	private GenericApplicationContext context;

	public static class Row {
		private String city;

		public String getCity() {
			return city;
		}

		public void setCity(String city) {
			this.city = city;
		}
	}

	@BeforeEach
	@SuppressWarnings("unchecked")
	void configure(@TempDir Path dir) throws IOException {
		Path input = Files.writeString(dir.resolve("input.txt"), FIRST + "부산");
		output = Files.writeString(dir.resolve("output.txt"), ORIGINAL);
		var parameters = new JobParametersBuilder()
			.addString("copy.reader.resource.type", "delimitedFile")
			.addString("copy.reader.resource.name", input.toString())
			.addString("copy.reader.field.names", "city")
			.addString("copy.reader.vo.type", Row.class.getName())
			.addString("copy.reader.delimiter", ",")
			.addString("copy.writer.resource.type", "delimitedFile")
			.addString("copy.writer.resource.name", output.toString())
			.addString("copy.writer.field.names", "city")
			.addString("copy.writer.delimiter", ",").toJobParameters();
		var step = new StepExecution(2L, "copy", new JobExecution(2L, new JobInstance(1L, "job"), parameters));
		step.setExecutionContext(checkpoint);
		var directReader = new DefaultItemReader<Row>();
		var directWriter = new DefaultItemWriter<Row>();
		directReader.beforeStep(step);
		directWriter.beforeStep(step);
		if (!xml) {
			reader = directReader;
			writer = directWriter;
			return;
		}

		StepSynchronizationManager.register(step);
		context = new GenericApplicationContext();
		context.getBeanFactory().registerScope("step", new StepScope());
		String beans = """
			<beans xmlns="http://www.springframework.org/schema/beans" xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
			  xsi:schemaLocation="http://www.springframework.org/schema/beans https://www.springframework.org/schema/beans/spring-beans.xsd">
			%s%s</beans>
			""".formatted(directReader.xml(), directWriter.xml());
		new XmlBeanDefinitionReader(context).loadBeanDefinitions(new ByteArrayResource(beans.getBytes(UTF_8)));
		context.refresh();
		reader = context.getBean("copy.reader", ItemStreamReader.class);
		writer = context.getBean("copy.writer", ItemStreamWriter.class);
	}

	@AfterEach
	void releaseScope() {
		if (context != null) {
			try {
				StepSynchronizationManager.release();
			} finally {
				context.close();
			}
		}
	}

	@ParameterizedTest
	@CsvSource({ "FlatFileItemReader, FlatFileItemWriter", "scopedTarget.copy.reader, scopedTarget.copy.writer" })
	void resumesAndUpdatesLegacyCheckpoint(String source, String target) throws Exception {
		checkpoint.putInt(source + ".read.count", 1);
		checkpoint.putLong(target + ".current.count", OFFSET);
		checkpoint.putLong(target + ".written", 1L);
		try {
			reader.open(checkpoint);
			writer.open(checkpoint);
			Row next = reader.read();
			assertEquals("부산", next.getCity());
			writer.write(Chunk.of(next));
			reader.update(checkpoint);
			writer.update(checkpoint);
		} finally {
			writer.close();
			reader.close();
		}

		// 커밋된 바이트는 보존하고 그 뒤의 미확정 데이터만 교체합니다.
		assertEquals(FIRST + "부산" + System.lineSeparator(), Files.readString(output));
		assertEquals(2, checkpoint.getInt(source + ".read.count"));
		assertEquals(Files.size(output), checkpoint.getLong(target + ".current.count"));
		assertEquals(2L, checkpoint.getLong(target + ".written"));
		assertFalse(checkpoint.containsKey("copy.reader.read.count"));
		assertFalse(checkpoint.containsKey("copy.writer.current.count"));
		assertFalse(checkpoint.containsKey("copy.writer.written"));
	}

	@Test
	void rejectsAmbiguousReader() {
		checkpoint.putInt("FlatFileItemReader.read.count", 1);
		checkpoint.putInt("copy.reader.read.count", 0);
		assertThrows(ItemStreamException.class, () -> reader.open(checkpoint));
	}

	@Test
	void rejectsAmbiguousWriterBeforeChangingFile() throws IOException {
		checkpoint.putLong("FlatFileItemWriter.current.count", OFFSET);
		checkpoint.putLong("FlatFileItemWriter.written", 1L);
		checkpoint.putLong("copy.writer.current.count", 0L);
		checkpoint.putLong("copy.writer.written", 0L);
		assertThrows(ItemStreamException.class, () -> writer.open(checkpoint));
		assertEquals(ORIGINAL, Files.readString(output));
	}

	@ParameterizedTest
	@ValueSource(strings = { "FlatFileItemWriter.current.count", "FlatFileItemWriter.written",
		"scopedTarget.copy.writer.current.count", "scopedTarget.copy.writer.written" })
	void rejectsIncompleteWriterBeforeChangingFile(String key) throws IOException {
		checkpoint.putLong(key, 1L);
		assertThrows(ItemStreamException.class, () -> writer.open(checkpoint));
		assertEquals(ORIGINAL, Files.readString(output));
	}
}
