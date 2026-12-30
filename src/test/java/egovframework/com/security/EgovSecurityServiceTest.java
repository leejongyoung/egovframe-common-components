package egovframework.com.security;

import egovframework.com.security.config.EgovSecurityTestConfig;
import egovframework.com.security.userdetails.EgovUserDetailsVO;
import jakarta.annotation.Resource;
import jakarta.servlet.Filter;
import org.egovframe.rte.fdl.security.config.EgovSecurityConfig;
import org.egovframe.rte.fdl.security.userdetails.util.EgovUserDetailsHelper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 원본: org.egovframe.rte.fdl.security.EgovSecurityServiceTest
 */
@SpringJUnitWebConfig(EgovSecurityTestConfig.class)
public class EgovSecurityServiceTest {

    private static final Logger LOGGER = LoggerFactory.getLogger(EgovSecurityServiceTest.class);

    @Autowired
    private AuthenticationManager authManager;

    @Autowired
    private EgovSecurityConfig config;

    @Autowired
    private SecurityContextRepository contextRepository;

    @Resource(name = "springSecurityFilterChain")
    private Filter securityFilterChain;

    @AfterEach
    public void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    public void testPropertiesConfigurationLoading() {
        assertNotNull(config, "EgovSecurityConfig 빈이 로드되어야 함");
        assertEquals("egovSecurityConfig", config.getId(), "conf 설정 파일에서 id 로드");
        assertEquals("dataSource", config.getDataSource());
        assertNotNull(config.getJdbcUsersByUsernameQuery());
        assertTrue(config.getJdbcUsersByUsernameQuery().contains("USERS"), "USERS 테이블 기반 쿼리");
        assertNotNull(config.getJdbcAuthoritiesByUsernameQuery());
        assertTrue(config.getJdbcAuthoritiesByUsernameQuery().contains("AUTHORITIES"), "AUTHORITIES 테이블 기반 쿼리");
        assertNotNull(config.getSqlHierarchicalRoles());
        assertTrue(config.getSqlHierarchicalRoles().contains("ROLESHIERARCHY"), "ROLESHIERARCHY 기반 계층 쿼리");
        assertNotNull(config.getSqlRolesAndUrl());
        assertTrue(config.getSqlRolesAndUrl().contains("ROLES") && config.getSqlRolesAndUrl().contains("AUTHROLES"),
                "ROLES/AUTHROLES 기반 URL-역할 매핑 쿼리");

        LOGGER.debug("### properties 설정 파일에서 로드된 security 설정: id={}", config.getId());
    }

    @Test
    public void testAllowAccessForAuthorizedUser() {

        for (String[] cred : new String[][] { { "user", "1" }, { "admin", "1" }, { "jimi", "jimi" }, { "test", "test" }, { "buyer", "buyer" } }) {
            UsernamePasswordAuthenticationToken login = new UsernamePasswordAuthenticationToken(cred[0], cred[1]);
            Authentication authentication = authManager.authenticate(login);
            assertTrue(authentication.isAuthenticated());
            assertEquals(cred[0], authentication.getName());
        }
    }

    @Test
    void testRejectAccessForUnauthorizedUser() {
        UsernamePasswordAuthenticationToken login = new UsernamePasswordAuthenticationToken("user", "wrongpw");

        assertThrows(BadCredentialsException.class, () -> {
            SecurityContextHolder.getContext().setAuthentication(authManager.authenticate(login));
        });
    }

    @Test
    public void testLoginUser() {
        SecurityContextHolder.getContext().setAuthentication(
                authManager.authenticate(new UsernamePasswordAuthenticationToken("user", "1")));

        List<String> authorities = EgovUserDetailsHelper.getAuthorities();
        assertNotNull(authorities, "user 권한 목록");
        assertTrue(authorities.contains("ROLE_USER"), "user는 ROLE_USER 보유");
        assertFalse(authorities.contains("ROLE_ADMIN"), "user는 ROLE_ADMIN 미보유");
        LOGGER.debug("#### user 로그인 후 권한: {}", authorities);
    }

    @Test
    public void testLoginAdmin() {
        SecurityContextHolder.getContext().setAuthentication(
                authManager.authenticate(new UsernamePasswordAuthenticationToken("admin", "1")));

        List<String> authorities = EgovUserDetailsHelper.getAuthorities();
        assertNotNull(authorities, "admin 권한 목록");
        assertTrue(authorities.contains("ROLE_ADMIN"), "admin은 ROLE_ADMIN 보유");
        LOGGER.debug("#### admin 로그인 후 권한: {}", authorities);
    }

    @Test
    public void testAccessRightsForUser() throws Exception {
        Authentication user = authManager.authenticate(new UsernamePasswordAuthenticationToken("user", "1"));
        for (String path : List.of("/", "/sample/list", "/sample/detail")) {
            assertAccess(user, path, true);
        }
        for (String path : List.of("/sample/add", "/sample/update", "/sample/delete")) {
            assertAccess(user, path, false);
        }
    }

    @Test
    public void testAccessRightsForAdmin() throws Exception {
        Authentication admin = authManager.authenticate(new UsernamePasswordAuthenticationToken("admin", "1"));
        for (String path : List.of("/", "/sample/list", "/sample/detail", "/sample/add", "/sample/update", "/sample/delete")) {
            assertAccess(admin, path, true);
        }
    }

    @Test
    public void testUserDetailsExt() {
        Boolean isAuthenticated = EgovUserDetailsHelper.isAuthenticated();
        assertFalse(isAuthenticated.booleanValue());
        EgovUserDetailsVO user = (EgovUserDetailsVO) EgovUserDetailsHelper.getAuthenticatedUser();
        assertNull(user);

        UsernamePasswordAuthenticationToken login = new UsernamePasswordAuthenticationToken("user", "1");
        SecurityContextHolder.getContext().setAuthentication(authManager.authenticate(login));
        assertTrue(EgovUserDetailsHelper.isAuthenticated().booleanValue());
        user = (EgovUserDetailsVO) EgovUserDetailsHelper.getAuthenticatedUser();
        assertNotNull(user);
        assertEquals("user", user.getUserId());
        assertNotNull(user.getUserName());
        assertNotNull(user.getBirthDay());
        assertNotNull(user.getSsn());

        login = new UsernamePasswordAuthenticationToken("admin", "1");
        SecurityContextHolder.getContext().setAuthentication(authManager.authenticate(login));
        assertTrue(EgovUserDetailsHelper.isAuthenticated().booleanValue());
        user = (EgovUserDetailsVO) EgovUserDetailsHelper.getAuthenticatedUser();
        assertNotNull(user);
        assertEquals("admin", user.getUserId());
        assertEquals("Admin", user.getUserName());

        login = new UsernamePasswordAuthenticationToken("jimi", "jimi");
        SecurityContextHolder.getContext().setAuthentication(authManager.authenticate(login));
        user = (EgovUserDetailsVO) EgovUserDetailsHelper.getAuthenticatedUser();
        assertNotNull(user);
        assertEquals("jimi", user.getUserId());
        assertEquals("jimi test", user.getUserName());
        assertEquals("19800102", user.getBirthDay());
        assertEquals("1234567890123", user.getSsn());

        login = new UsernamePasswordAuthenticationToken("test", "test");
        SecurityContextHolder.getContext().setAuthentication(authManager.authenticate(login));
        user = (EgovUserDetailsVO) EgovUserDetailsHelper.getAuthenticatedUser();
        assertNotNull(user);
        assertEquals("test", user.getUserId());
        assertEquals("Kim, Young-Su", user.getUserName());
        assertEquals("19800103", user.getBirthDay());
        assertEquals("1234567890123", user.getSsn());

        login = new UsernamePasswordAuthenticationToken("buyer", "buyer");
        SecurityContextHolder.getContext().setAuthentication(authManager.authenticate(login));
        user = (EgovUserDetailsVO) EgovUserDetailsHelper.getAuthenticatedUser();
        assertNotNull(user);
        assertEquals("buyer", user.getUserId());
        assertEquals("Lee, Man-hong", user.getUserName());
        assertEquals("19800104", user.getBirthDay());
        assertEquals("1234567890123", user.getSsn());
    }

    @Test
    public void testAuthoritiesAndRoleHierarchy() {

        UsernamePasswordAuthenticationToken login = new UsernamePasswordAuthenticationToken("user", "1");
        SecurityContextHolder.getContext().setAuthentication(authManager.authenticate(login));
        List<String> authorities = EgovUserDetailsHelper.getAuthorities();
        assertNotNull(authorities);
        assertTrue(authorities.contains("ROLE_USER"));
        assertTrue(authorities.contains("ROLE_RESTRICTED"));

        login = new UsernamePasswordAuthenticationToken("admin", "1");
        SecurityContextHolder.getContext().setAuthentication(authManager.authenticate(login));
        authorities = EgovUserDetailsHelper.getAuthorities();
        assertNotNull(authorities);
        assertTrue(authorities.contains("ROLE_ADMIN"));

        login = new UsernamePasswordAuthenticationToken("buyer", "buyer");
        SecurityContextHolder.getContext().setAuthentication(authManager.authenticate(login));
        authorities = EgovUserDetailsHelper.getAuthorities();
        assertNotNull(authorities);
        assertFalse(authorities.contains("ROLE_USER"));
        assertFalse(authorities.contains("ROLE_ADMIN"));
        assertTrue(authorities.contains("ROLE_RESTRICTED"));

        login = new UsernamePasswordAuthenticationToken("test", "test");
        SecurityContextHolder.getContext().setAuthentication(authManager.authenticate(login));
        authorities = EgovUserDetailsHelper.getAuthorities();
        assertNotNull(authorities);
        assertTrue(authorities.contains("ROLE_USER"));
        assertTrue(authorities.contains("ROLE_ADMIN"));
        assertTrue(authorities.contains("ROLE_RESTRICTED"));
    }

    private void assertAccess(Authentication authentication, String path, boolean allowed) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/app" + path);
        request.setContextPath("/app");
        request.setServletPath(path);
        MockHttpServletResponse response = new MockHttpServletResponse();
        contextRepository.saveContext(new SecurityContextImpl(authentication), request, response);

        MockFilterChain chain = new MockFilterChain();
        securityFilterChain.doFilter(request, response, chain);

        if (allowed) {
            assertNotNull(chain.getRequest(), path);
            assertEquals(200, response.getStatus(), path);
        } else {
            assertNull(chain.getRequest(), path);
            assertEquals(403, response.getStatus(), path);
            assertEquals(config.getAccessDeniedUrl(), response.getForwardedUrl(), path);
        }
        assertNull(SecurityContextHolder.getContext().getAuthentication(), path);
    }
}
