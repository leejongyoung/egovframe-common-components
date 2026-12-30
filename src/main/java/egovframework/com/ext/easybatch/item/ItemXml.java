package egovframework.com.ext.easybatch.item;

import org.springframework.core.io.FileSystemResource;

/** EasyBatch 설정을 Spring 빈 XML로 출력할 때 사용하는 공통 요소. */
final class ItemXml {

	private ItemXml() {
	}

	static String escape(String value) {
		return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
			.replace("\t", "&#9;").replace("\r", "&#13;").replace("\n", "&#10;");
	}

	static String stringArray(String[] values) {
		StringBuilder xml = new StringBuilder("<array value-type=\"java.lang.String\">");
		for (String value : values) {
			xml.append("<value>").append(escape(value)).append("</value>");
		}
		return xml.append("</array>").toString();
	}

	static String fileBean(String id, Class<?> itemType, String path, String strategy) {
		return """
			<bean id="%s" class="%s" scope="step">
			  <constructor-arg value="%1$s" />
			  <constructor-arg>
			    <bean class="%s">
			      <constructor-arg type="java.lang.String" value="%s" />
			    </bean>
			  </constructor-arg>
			  <constructor-arg>
			%s  </constructor-arg>
			</bean>
			""".formatted(escape(id), itemType.getName(), FileSystemResource.class.getName(), escape(path), strategy.indent(4));
	}
}
