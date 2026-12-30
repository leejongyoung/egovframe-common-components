package egovframework.com.ext.easybatch.item;

import javax.sql.DataSource;

import org.springframework.batch.infrastructure.item.ExecutionContext;
import org.springframework.batch.infrastructure.item.ItemStreamException;
import org.springframework.batch.infrastructure.item.database.JdbcCursorItemReader;
import org.springframework.batch.infrastructure.item.file.FlatFileItemReader;
import org.springframework.batch.infrastructure.item.file.FlatFileItemWriter;
import org.springframework.batch.infrastructure.item.file.LineMapper;
import org.springframework.batch.infrastructure.item.file.transform.LineAggregator;
import org.springframework.core.io.Resource;
import org.springframework.core.io.WritableResource;
import org.springframework.jdbc.core.RowMapper;

/** 직접 설정과 생성 XML에서 같은 체크포인트를 사용하는 EasyBatch 스트림. */
public final class RestartableStreams {

	private RestartableStreams() {
	}

	// 빈 이름과 스코프 프록시가 결정된 뒤, 파일을 열기 전에 기존 저장 이름을 선택합니다.
	private static String checkpoint(ExecutionContext context, String id, Class<?> delegate) {
		String found = null;
		for (String name : new String[] { id, delegate.getSimpleName(), "scopedTarget." + id }) {
			if (delegate == FlatFileItemWriter.class) {
				boolean position = context.containsKey(name + ".current.count");
				if (position != context.containsKey(name + ".written")) {
					throw new ItemStreamException(name + "의 파일 위치와 기록 건수가 함께 필요합니다.");
				}
				if (!position) {
					continue;
				}
			} else if (!context.containsKey(name + ".read.count")) {
				continue;
			}
			if (found != null) {
				throw new ItemStreamException(id + "의 체크포인트가 중복됩니다: " + found + ", " + name);
			}
			found = name;
		}
		return found == null ? id : found;
	}

	public static class FileReader<T> extends FlatFileItemReader<T> {
		private final String id;

		public FileReader(String id, Resource resource, LineMapper<T> mapper) {
			super(resource, mapper);
			this.id = id;
		}

		@Override
		public void open(ExecutionContext context) {
			setName(checkpoint(context, id, FlatFileItemReader.class));
			super.open(context);
		}
	}

	public static class CursorReader<T> extends JdbcCursorItemReader<T> {
		private final String id;

		public CursorReader(String id, DataSource dataSource, String sql, RowMapper<T> mapper) {
			super(dataSource, sql, mapper);
			this.id = id;
		}

		@Override
		public void open(ExecutionContext context) {
			setName(checkpoint(context, id, JdbcCursorItemReader.class));
			super.open(context);
		}
	}

	public static class FileWriter<T> extends FlatFileItemWriter<T> {
		private final String id;

		public FileWriter(String id, WritableResource resource, LineAggregator<T> aggregator) {
			super(resource, aggregator);
			this.id = id;
		}

		@Override
		public void open(ExecutionContext context) {
			setName(checkpoint(context, id, FlatFileItemWriter.class));
			super.open(context);
		}
	}
}
