package egovframework.com.cop.smt.mtm.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.ImportResource;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.transaction.annotation.Transactional;

import egovframework.com.cmm.config.EgovConfigCryptoTest;
import egovframework.com.cop.smt.mtm.service.MemoTodoVO;
import egovframework.com.test.DatabaseProfiles;

@ExtendWith(SpringExtension.class)
@ContextConfiguration(classes = MemoTodoVersionTest.Config.class)
@ActiveProfiles(value = "dummy", resolver = DatabaseProfiles.class)
@Transactional
class MemoTodoVersionTest {

	@Configuration
	@ImportResource("classpath*:/egovframework/spring/com/test-context-dao.xml")
	@Import({ EgovConfigCryptoTest.class, MemoTodoDAO.class })
	static class Config {
	}

	@Autowired
	private MemoTodoDAO dao;

	@Test
	void missingAndReusedVersionsCannotChangeOrDeleteTheMemo() {
		MemoTodoVO memo = new MemoTodoVO();
		memo.setTodoId(UUID.randomUUID().toString().substring(0, 20));
		memo.setWrterId("memo-owner");
		memo.setFrstRegisterId(memo.getWrterId());
		memo.setLastUpdusrId(memo.getWrterId());
		memo.setTodoNm("기존 메모");
		memo.setTodoCn("기존 본문");
		memo.setTodoBeginTime("2026-12-310900");
		memo.setTodoEndTime("2026-12-311000");
		dao.insertMemoTodo(memo);

		memo.setTodoNm("버전 없는 요청");
		assertFalse(dao.updateMemoTodo(memo));
		assertFalse(dao.deleteMemoTodo(memo));
		MemoTodoVO loaded = dao.selectMemoTodo(memo);
		assertEquals(0L, loaded.getTodoVersion());
		assertEquals("기존 메모", loaded.getTodoNm());
		loaded.setTodoNm("먼저 저장한 메모");
		assertTrue(dao.updateMemoTodo(loaded));
		loaded.setTodoNm("오래된 요청");
		assertFalse(dao.updateMemoTodo(loaded));
		assertFalse(dao.deleteMemoTodo(loaded));
		MemoTodoVO latest = dao.selectMemoTodo(memo);
		assertEquals(1L, latest.getTodoVersion());
		assertEquals("먼저 저장한 메모", latest.getTodoNm());
		assertTrue(dao.deleteMemoTodo(latest));
		assertNull(dao.selectMemoTodo(memo));
	}
}
