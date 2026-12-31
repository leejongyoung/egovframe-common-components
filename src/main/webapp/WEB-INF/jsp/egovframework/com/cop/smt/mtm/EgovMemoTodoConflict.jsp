<%@ page contentType="text/html; charset=utf-8" %>
<%@ taglib prefix="c" uri="http://java.sun.com/jsp/jstl/core" %>
<%@ taglib prefix="spring" uri="http://www.springframework.org/tags" %>
<%@ taglib prefix="form" uri="http://www.springframework.org/tags/form" %>
<% response.setStatus(HttpServletResponse.SC_CONFLICT); %>
<!DOCTYPE html>
<html lang="${pageContext.response.locale.language}">
<head>
<meta charset="utf-8">
<title><spring:message code="comCopSmtMtm.conflict.title"/></title>
<link href="<c:url value='/css/egovframework/com/com.css'/>" rel="stylesheet">
<link href="<c:url value='/css/egovframework/com/button.css'/>" rel="stylesheet">
</head>
<body>
<main class="wTableFrm">
	<h2><spring:message code="comCopSmtMtm.conflict.title"/></h2>
	<p role="alert"><spring:message code="comCopSmtMtm.conflict.notice"/></p>
	<c:if test="${not empty memoTodoVO.todoNm}">
		<h3><spring:message code="comCopSmtMtm.conflict.draft"/></h3>
		<table class="wTable">
			<tr><th scope="row"><spring:message code="comCopSmtMtm.memoToDo.validate.todoDe"/></th>
				<td><c:out value="${memoTodoVO.todoDe}"/> <c:out value="${memoTodoVO.todoBeginHour}"/>:<c:out value="${memoTodoVO.todoBeginMin}"/> ~ <c:out value="${memoTodoVO.todoEndHour}"/>:<c:out value="${memoTodoVO.todoEndMin}"/></td></tr>
			<tr><th scope="row"><spring:message code="comCopSmtMtm.memoToDo.validate.todoNm"/></th>
				<td class="left"><c:out value="${memoTodoVO.todoNm}"/></td></tr>
			<tr><th scope="row"><spring:message code="comCopSmtMtm.memoToDo.validate.todoCn"/></th>
				<td class="left" style="white-space: pre-wrap; overflow-wrap: anywhere"><c:out value="${memoTodoVO.todoCn}"/></td></tr>
		</table>
	</c:if>
	<form:form modelAttribute="memoTodoVO" method="post" action="${pageContext.request.contextPath}/cop/smt/mtm/selectMemoTodo.do">
		<form:hidden path="todoId" />
		<div class="btn"><input type="submit" class="s_submit" value="<spring:message code='comCopSmtMtm.conflict.latest'/>" /></div>
	</form:form>
</main>
</body>
</html>
