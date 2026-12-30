/*
 * eGovFrame EasyBatch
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

import javax.sql.DataSource;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.batch.core.annotation.BeforeStep;
import org.springframework.batch.core.job.parameters.JobParameters;
import org.springframework.batch.core.step.StepExecution;
import org.springframework.batch.infrastructure.item.ExecutionContext;
import org.springframework.batch.infrastructure.item.ItemStreamException;
import org.springframework.batch.infrastructure.item.ItemStreamReader;
import org.springframework.batch.infrastructure.item.database.JdbcCursorItemReader;
import org.springframework.batch.infrastructure.item.database.JdbcParameterUtils;
import org.springframework.batch.infrastructure.item.file.FlatFileItemReader;
import org.springframework.batch.infrastructure.item.file.mapping.BeanWrapperFieldSetMapper;
import org.springframework.batch.infrastructure.item.file.mapping.DefaultLineMapper;
import org.springframework.batch.infrastructure.item.file.transform.AbstractLineTokenizer;
import org.springframework.batch.infrastructure.item.file.transform.DelimitedLineTokenizer;
import org.springframework.batch.infrastructure.item.file.transform.FixedLengthTokenizer;
import org.springframework.batch.infrastructure.item.file.transform.Range;
import org.springframework.batch.infrastructure.item.file.transform.RangeArrayPropertyEditor;
import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.core.ArgumentPreparedStatementSetter;
import org.springframework.jdbc.core.BeanPropertyRowMapper;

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
 *   2022.11.11    김혜준           시큐어코딩 처리
 *
 * </pre>
 */
public class DefaultItemReader<T> implements ItemStreamReader<T> {

	private static final Logger LOGGER = LoggerFactory.getLogger(DefaultItemReader.class);

	// Input Resource Type - key
	private static final String XML_CONF_FLAG_KEY = ".reader.xml.conf.flag";

	private static final String READER_RESOURCE_TYPE_KEY = ".reader.resource.type";

	private static final String READER_RESOURCE_NAME_KEY = ".reader.resource.name";
	private static final String READER_FIELD_NAMES_KEY = ".reader.field.names";
	private static final String READER_VO_TYPE_KEY = ".reader.vo.type";
	private static final String READER_DELIMITER_KEY = ".reader.delimiter";
	private static final String READER_COLUMNS_KEY = ".reader.columns";

	private static final String READER_SQL_KEY = ".reader.sql";
	private static final String READER_PARAMS_KEY = ".reader.params";

	// Input Resource Type - Value
	private static final String DELIMITED_FILE_TYPE = "delimitedFile";
	private static final String FIXED_LENGTH_FILE_TYPE = "fixedLengthFile";
	private static final String JDBC_DB_TYPE = "jdbcDb";

	private boolean printXmlConf;
	private ItemStreamReader<T> reader;
	private String stepName;
	private String readerResourceType;
	private Class<T> voType;

	private String resourceName;
	private String[] fieldNames;
	private String delimiter;
	private Range[] ranges;

	private DataSource dataSource;
	private String sql;
	private String[] params;

	public void setDataSource(DataSource dataSource) {
		this.dataSource = dataSource;
	}

	@BeforeStep
	@SuppressWarnings("unchecked")
	public void beforeStep(StepExecution stepExecution) {
		stepName = stepExecution.getStepName();
		JobParameters jobParameters = stepExecution.getJobExecution().getJobParameters();
		printXmlConf = Boolean.parseBoolean(jobParameters.getString(stepName + XML_CONF_FLAG_KEY));
		readerResourceType = jobParameters.getString(stepName + READER_RESOURCE_TYPE_KEY);
		String type = jobParameters.getString(stepName + READER_VO_TYPE_KEY);

		if (DELIMITED_FILE_TYPE.equalsIgnoreCase(readerResourceType)
			|| FIXED_LENGTH_FILE_TYPE.equalsIgnoreCase(readerResourceType)) {
			resourceName = jobParameters.getString(stepName + READER_RESOURCE_NAME_KEY);
			String names = jobParameters.getString(stepName + READER_FIELD_NAMES_KEY);
			if (resourceName == null || names == null || names.isEmpty() || type == null) {
				throw new IllegalArgumentException(stepName + "스텝의 Reader 설정에서 resource.name, field.names, vo.type은 필수입니다.");
			}
			fieldNames = names.split(",");
			if (DELIMITED_FILE_TYPE.equalsIgnoreCase(readerResourceType)) {
				delimiter = jobParameters.getString(stepName + READER_DELIMITER_KEY);
				if (delimiter == null || delimiter.isEmpty()) {
					throw new IllegalArgumentException(stepName + READER_DELIMITER_KEY + "=, 처럼 구분자를 입력하세요.");
				}
			} else {
				String columns = jobParameters.getString(stepName + READER_COLUMNS_KEY);
				if (columns == null) {
					throw new IllegalArgumentException(stepName + READER_COLUMNS_KEY + "=1-9,10-11 처럼 열 범위를 입력하세요.");
				}
				RangeArrayPropertyEditor editor = new RangeArrayPropertyEditor();
				editor.setAsText(columns);
				ranges = (Range[])editor.getValue();
			}
		} else if (JDBC_DB_TYPE.equalsIgnoreCase(readerResourceType)) {
			sql = jobParameters.getString(stepName + READER_SQL_KEY);
			if (sql == null || type == null) {
				throw new IllegalArgumentException(stepName + "스텝의 Reader 설정에서 sql, vo.type은 필수입니다.");
			}
			String arguments = jobParameters.getString(stepName + READER_PARAMS_KEY);
			params = arguments != null && JdbcParameterUtils.countParameterPlaceholders(sql, null) > 0
				? arguments.split(",", -1) : null;
		} else {
			throw new IllegalArgumentException(stepName + READER_RESOURCE_TYPE_KEY
				+ "에 입력 리소스 타입을 지정하세요: delimitedFile, fixedLengthFile, jdbcDb");
		}

		try {
			voType = (Class<T>)Class.forName(type);
		} catch (ClassNotFoundException e) {
			throw new IllegalArgumentException(stepName + "스텝의 Reader VO 클래스를 찾을 수 없습니다: " + type, e);
		}
	}

	@Override
	public void open(ExecutionContext executionContext) throws ItemStreamException {
		if (JDBC_DB_TYPE.equalsIgnoreCase(readerResourceType)) {
			JdbcCursorItemReader<T> cursor = new RestartableStreams.CursorReader<>(stepName + ".reader",
				dataSource, sql, new BeanPropertyRowMapper<>(voType));
			if (params != null) {
				cursor.setPreparedStatementSetter(new ArgumentPreparedStatementSetter(params));
			}
			reader = cursor;
		} else {
			reader = fileReader();
		}
		if (printXmlConf) {
			LOGGER.info("======= {} READER 설정(XML 버전) =========\n{}================================================",
				stepName, xml());
		}
		reader.open(executionContext);
	}

	private FlatFileItemReader<T> fileReader() {
		AbstractLineTokenizer tokenizer = DELIMITED_FILE_TYPE.equalsIgnoreCase(readerResourceType)
			? new DelimitedLineTokenizer(delimiter) : new FixedLengthTokenizer(ranges);
		tokenizer.setNames(fieldNames);

		BeanWrapperFieldSetMapper<T> mapper = new BeanWrapperFieldSetMapper<>();
		mapper.setTargetType(voType);
		mapper.setDistanceLimit(0);
		try {
			mapper.afterPropertiesSet();
		} catch (Exception e) {
			throw new ItemStreamException(stepName + "스텝의 Reader VO 매핑 초기화에 실패하였습니다.", e);
		}

		DefaultLineMapper<T> lineMapper = new DefaultLineMapper<>();
		lineMapper.setLineTokenizer(tokenizer);
		lineMapper.setFieldSetMapper(mapper);
		lineMapper.afterPropertiesSet();
		return new RestartableStreams.FileReader<>(stepName + ".reader", new FileSystemResource(resourceName), lineMapper);
	}

	@Override
	public T read() throws Exception {
		return reader.read();
	}

	@Override
	public void update(ExecutionContext executionContext) throws ItemStreamException {
		reader.update(executionContext);
	}

	@Override
	public void close() throws ItemStreamException {
		if (reader != null) {
			reader.close();
		}
	}

	String xml() {
		return JDBC_DB_TYPE.equalsIgnoreCase(readerResourceType) ? jdbcXml() : fileXml();
	}

	private String fileXml() {
		String tokenizer;
		String argument;
		if (DELIMITED_FILE_TYPE.equalsIgnoreCase(readerResourceType)) {
			tokenizer = DelimitedLineTokenizer.class.getName();
			argument = "<constructor-arg value=\"" + ItemXml.escape(delimiter) + "\" />";
		} else {
			tokenizer = FixedLengthTokenizer.class.getName();
			StringBuilder columns = new StringBuilder("<constructor-arg><array>");
			for (Range range : ranges) {
				columns.append("<bean class=\"").append(Range.class.getName()).append("\">")
					.append("<constructor-arg value=\"").append(range.getMin()).append("\" />")
					.append("<constructor-arg value=\"").append(range.getMax()).append("\" /></bean>");
			}
			argument = columns.append("</array></constructor-arg>").toString();
		}
		String lineMapper = """
			<bean class="%s">
			  <property name="lineTokenizer">
			    <bean class="%s">
			      %s
			      <property name="names">%s</property>
			    </bean>
			  </property>
			  <property name="fieldSetMapper">
			    <bean class="%s">
			      <property name="targetType" value="%s" />
			      <property name="distanceLimit" value="0" />
			    </bean>
			  </property>
			</bean>
			""".formatted(DefaultLineMapper.class.getName(), tokenizer, argument, ItemXml.stringArray(fieldNames),
				BeanWrapperFieldSetMapper.class.getName(), voType.getName());
		return ItemXml.fileBean(stepName + ".reader", RestartableStreams.FileReader.class, resourceName, lineMapper);
	}

	private String jdbcXml() {
		String setter = params == null ? "" : """
			  <property name="preparedStatementSetter">
			    <bean class="%s">
			      <constructor-arg>%s</constructor-arg>
			    </bean>
			  </property>
			""".formatted(ArgumentPreparedStatementSetter.class.getName(), ItemXml.stringArray(params));
		return """
			<bean id="%1$s.reader" class="%2$s" scope="step">
			  <constructor-arg value="%1$s.reader" />
			  <constructor-arg ref="dataSource" />
			  <constructor-arg value="%3$s" />
			  <constructor-arg>
			    <bean class="%4$s">
			      <property name="mappedClass" value="%5$s" />
			    </bean>
			  </constructor-arg>
			%6$s</bean>
			""".formatted(ItemXml.escape(stepName), RestartableStreams.CursorReader.class.getName(), ItemXml.escape(sql),
				BeanPropertyRowMapper.class.getName(), voType.getName(), setter);
	}
}
