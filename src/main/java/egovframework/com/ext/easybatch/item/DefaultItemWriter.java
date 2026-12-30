/*
 * eGovFrame Easy Batch
 * Copyright The eGovFrame Open Community (http://open.egovframe.go.kr)).
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 * @author 서경석(슈퍼개발자K3)
 */
package egovframework.com.ext.easybatch.item;

import java.sql.PreparedStatement;
import java.sql.SQLException;

import javax.sql.DataSource;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.batch.core.annotation.BeforeStep;
import org.springframework.batch.core.job.parameters.JobParameters;
import org.springframework.batch.core.step.StepExecution;
import org.springframework.batch.infrastructure.item.Chunk;
import org.springframework.batch.infrastructure.item.ExecutionContext;
import org.springframework.batch.infrastructure.item.ItemStream;
import org.springframework.batch.infrastructure.item.ItemStreamException;
import org.springframework.batch.infrastructure.item.ItemStreamWriter;
import org.springframework.batch.infrastructure.item.ItemWriter;
import org.springframework.batch.infrastructure.item.database.ItemPreparedStatementSetter;
import org.springframework.batch.infrastructure.item.database.JdbcBatchItemWriter;
import org.springframework.batch.infrastructure.item.file.FlatFileItemWriter;
import org.springframework.batch.infrastructure.item.file.transform.BeanWrapperFieldExtractor;
import org.springframework.batch.infrastructure.item.file.transform.DelimitedLineAggregator;
import org.springframework.batch.infrastructure.item.file.transform.ExtractorLineAggregator;
import org.springframework.batch.infrastructure.item.file.transform.FormatterLineAggregator;
import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.core.StatementCreatorUtils;
import org.springframework.jdbc.core.namedparam.BeanPropertySqlParameterSource;

/**
 * @author 서경석
 * @since 2014.11.05
 * @version 1.0
 * @see
 *
 * <pre>
 * << 개정이력(Modification Information) >>
 *
 *   수정일        수정자           수정내용
 *  -------       --------          ---------------------------
 *   2014.11.05    서경석           최초 생성
 *   2014.11.28    표준프레임워크	공통컴포넌트 추가 적용 (패키지 변경)
 *
 * </pre>
 */
public class DefaultItemWriter<T> implements ItemStreamWriter<T> {

	private static final Logger LOGGER = LoggerFactory.getLogger(DefaultItemWriter.class);

	// Output Resource Type - key
	private static final String XML_CONF_FLAG_KEY = ".writer.xml.conf.flag";

	private static final String WRITER_RESOURCE_TYPE_KEY = ".writer.resource.type";

	private static final String WRITER_RESOURCE_NAME_KEY = ".writer.resource.name";
	private static final String WRITER_FIELD_NAMES_KEY = ".writer.field.names";
	private static final String WRITER_FIELD_RANGES_KEY = ".writer.field.ranges";
	private static final String WRITER_DELIMITER_KEY = ".writer.delimiter";

	private static final String WRITER_SQL_KEY = ".writer.sql";
	private static final String WRITER_PARAMS_KEY = ".writer.params";

	// Output Resource Type - Value
	private static final String DELIMITED_FILE_TYPE = "delimitedFile";
	private static final String FIXED_LENGTH_FILE_TYPE = "fixedLengthFile";
	private static final String JDBC_DB_TYPE = "jdbcDb";

	private boolean printXmlConf;
	private ItemWriter<T> writer;
	private String stepName;
	private String writerResourceType;

	private String resourceName;
	private String[] fieldNames;
	private String delimiter;
	private String format;
	private int lineWidth;

	private DataSource dataSource;
	private String sql;
	private String[] params;

	public void setDataSource(DataSource dataSource) {
		this.dataSource = dataSource;
	}

	@BeforeStep
	public void beforeStep(StepExecution stepExecution) {
		stepName = stepExecution.getStepName();
		JobParameters jobParameters = stepExecution.getJobExecution().getJobParameters();
		printXmlConf = Boolean.parseBoolean(jobParameters.getString(stepName + XML_CONF_FLAG_KEY));
		writerResourceType = jobParameters.getString(stepName + WRITER_RESOURCE_TYPE_KEY);

		if (DELIMITED_FILE_TYPE.equalsIgnoreCase(writerResourceType)
			|| FIXED_LENGTH_FILE_TYPE.equalsIgnoreCase(writerResourceType)) {
			resourceName = jobParameters.getString(stepName + WRITER_RESOURCE_NAME_KEY);
			String names = jobParameters.getString(stepName + WRITER_FIELD_NAMES_KEY);
			if (resourceName == null || names == null || names.isEmpty()) {
				throw new IllegalArgumentException(stepName + "스텝의 Writer 설정에서 resource.name, field.names는 필수입니다.");
			}
			fieldNames = names.split(",");
			if (DELIMITED_FILE_TYPE.equalsIgnoreCase(writerResourceType)) {
				delimiter = jobParameters.getString(stepName + WRITER_DELIMITER_KEY);
				if (delimiter == null) {
					throw new IllegalArgumentException(stepName + WRITER_DELIMITER_KEY + "=, 처럼 구분자를 입력하세요.");
				}
			} else {
				configureFixedLength(jobParameters.getString(stepName + WRITER_FIELD_RANGES_KEY));
			}
		} else if (JDBC_DB_TYPE.equalsIgnoreCase(writerResourceType)) {
			sql = jobParameters.getString(stepName + WRITER_SQL_KEY);
			String names = jobParameters.getString(stepName + WRITER_PARAMS_KEY);
			if (sql == null || names == null) {
				throw new IllegalArgumentException(stepName + "스텝의 Writer 설정에서 sql, params는 필수입니다.");
			}
			params = names.split(",");
		} else {
			throw new IllegalArgumentException(stepName + WRITER_RESOURCE_TYPE_KEY
				+ "에 출력 리소스 타입을 지정하세요: delimitedFile, fixedLengthFile, jdbcDb");
		}
	}

	private void configureFixedLength(String ranges) {
		if (ranges == null) {
			throw new IllegalArgumentException(stepName + WRITER_FIELD_RANGES_KEY + "=9,2 처럼 필드 너비를 입력하세요.");
		}
		String[] widths = ranges.split(",");
		if (widths.length != fieldNames.length) {
			throw new IllegalArgumentException(stepName + "스텝의 필드 이름과 너비 개수가 일치하지 않습니다.");
		}
		StringBuilder pattern = new StringBuilder();
		lineWidth = 0;
		for (String width : widths) {
			int size = Integer.parseInt(width.trim());
			if (size <= 0) {
				throw new IllegalArgumentException(stepName + "스텝의 필드 너비는 양수여야 합니다.");
			}
			// 오른쪽을 공백으로 채우되, 너비를 넘는 값은 자르지 않고 전체 길이 검사에서 거부한다.
			pattern.append("%-").append(size).append('s');
			lineWidth = Math.addExact(lineWidth, size);
		}
		format = pattern.toString();
	}

	@Override
	public void open(ExecutionContext executionContext) throws ItemStreamException {
		if (JDBC_DB_TYPE.equalsIgnoreCase(writerResourceType)) {
			JdbcBatchItemWriter<T> jdbc = new JdbcBatchItemWriter<>();
			jdbc.setDataSource(dataSource);
			jdbc.setSql(sql);
			jdbc.setItemPreparedStatementSetter(new PropertyStatementSetter<>(params));
			jdbc.setAssertUpdates(true);
			jdbc.afterPropertiesSet();
			writer = jdbc;
		} else {
			writer = fileWriter();
		}
		if (printXmlConf) {
			LOGGER.info("======= {} WRITER 설정(XML 버전) =========\n{}================================================",
				stepName, xml());
		}
		if (writer instanceof ItemStream stream) {
			stream.open(executionContext);
		}
	}

	private FlatFileItemWriter<T> fileWriter() {
		ExtractorLineAggregator<T> aggregator;
		if (DELIMITED_FILE_TYPE.equalsIgnoreCase(writerResourceType)) {
			DelimitedLineAggregator<T> delimited = new DelimitedLineAggregator<>();
			delimited.setDelimiter(delimiter);
			aggregator = delimited;
		} else {
			FormatterLineAggregator<T> fixed = new FormatterLineAggregator<>(format);
			fixed.setMaximumLength(lineWidth);
			aggregator = fixed;
		}
		aggregator.setFieldExtractor(new BeanWrapperFieldExtractor<>(fieldNames));
		FlatFileItemWriter<T> file = new RestartableStreams.FileWriter<>(stepName + ".writer",
			new FileSystemResource(resourceName), aggregator);
		try {
			file.afterPropertiesSet();
		} catch (Exception e) {
			throw new ItemStreamException(stepName + "스텝의 FlatFileItemWriter 초기화에 실패하였습니다.", e);
		}
		return file;
	}

	@Override
	public void write(Chunk<? extends T> chunk) throws Exception {
		writer.write(chunk);
	}

	@Override
	public void update(ExecutionContext executionContext) throws ItemStreamException {
		if (writer instanceof ItemStream stream) {
			stream.update(executionContext);
		}
	}

	@Override
	public void close() throws ItemStreamException {
		if (writer instanceof ItemStream stream) {
			stream.close();
		}
	}

	/** writer.params 순서대로 VO 속성을 SQL의 '?'에 바인딩한다. */
	public static final class PropertyStatementSetter<T> implements ItemPreparedStatementSetter<T> {

		private final String[] names;

		public PropertyStatementSetter(String[] names) {
			this.names = names;
		}

		@Override
		public void setValues(T item, PreparedStatement ps) throws SQLException {
			BeanPropertySqlParameterSource source = new BeanPropertySqlParameterSource(item);
			for (int i = 0; i < names.length; i++) {
				String name = names[i];
				StatementCreatorUtils.setParameterValue(ps, i + 1, source.getSqlType(name), source.getValue(name));
			}
		}
	}

	String xml() {
		return JDBC_DB_TYPE.equalsIgnoreCase(writerResourceType) ? jdbcXml() : fileXml();
	}

	private String fileXml() {
		String aggregator;
		String settings;
		if (DELIMITED_FILE_TYPE.equalsIgnoreCase(writerResourceType)) {
			aggregator = DelimitedLineAggregator.class.getName();
			settings = "<property name=\"delimiter\" value=\"" + ItemXml.escape(delimiter) + "\" />";
		} else {
			aggregator = FormatterLineAggregator.class.getName();
			settings = "<constructor-arg value=\"" + format + "\" />\n"
				+ "  <property name=\"maximumLength\" value=\"" + lineWidth + "\" />";
		}
		String lineAggregator = """
			<bean class="%s">
			  %s
			  <property name="fieldExtractor">
			    <bean class="%s">
			      <constructor-arg>%s</constructor-arg>
			    </bean>
			  </property>
			</bean>
			""".formatted(aggregator, settings, BeanWrapperFieldExtractor.class.getName(), ItemXml.stringArray(fieldNames));
		return ItemXml.fileBean(stepName + ".writer", RestartableStreams.FileWriter.class, resourceName, lineAggregator);
	}

	private String jdbcXml() {
		return """
			<bean id="%s.writer" class="%s">
			  <property name="dataSource" ref="dataSource" />
			  <property name="sql" value="%s" />
			  <property name="assertUpdates" value="true" />
			  <property name="itemPreparedStatementSetter">
			    <bean class="%s">
			      <constructor-arg>%s</constructor-arg>
			    </bean>
			  </property>
			</bean>
			""".formatted(ItemXml.escape(stepName), JdbcBatchItemWriter.class.getName(), ItemXml.escape(sql),
				PropertyStatementSetter.class.getName(), ItemXml.stringArray(params));
	}
}
