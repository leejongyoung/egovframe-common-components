package egovframework.com.security;

import egovframework.com.security.config.EgovSecurityTestConfig;
import egovframework.com.security.web.CategoryController;
import jakarta.annotation.Resource;
import jakarta.servlet.Filter;
import org.egovframe.rte.fdl.security.bean.EgovReloadableFilterInvocationSecurityMetadataSource;
import org.egovframe.rte.fdl.security.config.EgovSecurityConfig;
import org.egovframe.rte.fdl.security.userdetails.util.EgovUserDetailsHelper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.ConfigAttribute;
import org.springframework.security.access.SecurityConfig;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.FilterInvocation;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;

import java.net.URI;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringJUnitWebConfig(EgovSecurityTestConfig.class)
public class EgovSecurityConfigTest {

    @Autowired
    private EgovSecurityConfig config;

    @Autowired
    private EgovReloadableFilterInvocationSecurityMetadataSource metadataSource;

    @Autowired
    private CategoryController categoryController;

    @Autowired
    private AuthenticationManager authenticationManager;

    @Resource(name = "springSecurityFilterChain")
    private Filter securityFilterChain;

    @AfterEach
    public void onTearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    public void testMethodAndRoleMapping() {
        SecurityContextHolder.getContext().setAuthentication(
                authenticationManager.authenticate(new UsernamePasswordAuthenticationToken("buyer", "buyer")));
        assertThrows(AccessDeniedException.class, categoryController::selectCategoryList);

        SecurityContextHolder.getContext().setAuthentication(
                authenticationManager.authenticate(new UsernamePasswordAuthenticationToken("user", "1")));
        categoryController.selectCategoryList();
    }

    @Test
    public void testFailedMethodAndRoleMapping() {
        assertEquals("/sale/registerCategory", categoryController.addCategoryView());
    }

    private static MockHttpServletRequest request(String method, String path) {
        MockHttpServletRequest request = new MockHttpServletRequest(method, "/app" + path);
        request.setContextPath("/app");
        request.setServletPath(path);
        return request;
    }

    private Collection<ConfigAttribute> attributes(String path) {
        return metadataSource.getAttributes(new FilterInvocation(request("POST", path),
                new MockHttpServletResponse(), new MockFilterChain()));
    }

    @Test
    public void testURLAndRoleMapping() {
        assertTrue(attributes("/sample/detail").contains(new SecurityConfig("ROLE_USER")));
        assertTrue(attributes("/sample/add").contains(new SecurityConfig("ROLE_ADMIN")));
        assertTrue(attributes("/test.do").contains(new SecurityConfig("ROLE_USER")));
        assertTrue(attributes("/sale/index.do").contains(new SecurityConfig("ROLE_RESTRICTED")));
    }

    @Test
    public void testFailedURLAndRoleMapping() {
        assertNull(attributes("/index.do"));
    }

    @Test
    public void testSuccessfulUrlInvocation() throws Exception {
        for (String path : List.of("/sample/detail", "/sample/add", "/test.do")) {
            MockHttpServletResponse response = new MockHttpServletResponse();
            MockFilterChain chain = new MockFilterChain();
            securityFilterChain.doFilter(request("GET", path), response, chain);
            assertNull(chain.getRequest(), path);
            assertEquals("/app" + config.getLoginUrl(), URI.create(response.getRedirectedUrl()).getPath(), path);
        }
    }

    @Test
    void unauthenticatedJsonRequestDoesNotRedirectToLogin() throws Exception {
        MockHttpServletRequest request = request("GET", "/sample/detail");
        request.addHeader("Accept", "application/json");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        securityFilterChain.doFilter(request, response, chain);
        assertNull(chain.getRequest());
        assertEquals(401, response.getStatus());
        assertNull(response.getRedirectedUrl());
    }

    @Test
    public void testFailureUrlInvocation() throws Exception {
        for (String path : List.of("/index.do", "/sale/index.doit")) {
            MockHttpServletResponse response = new MockHttpServletResponse();
            MockFilterChain chain = new MockFilterChain();
            securityFilterChain.doFilter(request("GET", path), response, chain);
            assertNotNull(chain.getRequest(), path);
            assertNull(response.getRedirectedUrl(), path);
        }
    }

    @Test
    public void testPropertiesConfigurationLoading() {

        assertEquals("egovSecurityConfig", config.getId());
        assertEquals("/uat/uia/egovLoginUsr.do", config.getLoginUrl());
        assertEquals("/uat/uia/egovLoginUsr.do", config.getLogoutSuccessUrl());
        assertEquals("/uat/uia/egovLoginUsr.do?login_error=1", config.getLoginFailureUrl());
        assertEquals("/sec/ram/accessDenied.do", config.getAccessDeniedUrl());
        assertEquals("dataSource", config.getDataSource());

        assertTrue(config.getJdbcUsersByUsernameQuery().contains("USERS") && config.getJdbcUsersByUsernameQuery().contains("USER_PASSWORD"));
        assertTrue(config.getJdbcAuthoritiesByUsernameQuery().contains("AUTHORITIES") && config.getJdbcAuthoritiesByUsernameQuery().contains("AUTHOR_CODE"));
        assertTrue(config.getJdbcMapClass().contains("UserDetailsMapping"));

        assertEquals("regex", config.getRequestMatcherType());
        assertEquals("plaintext", config.getHash());
        assertFalse(config.isHashBase64());
        assertEquals(1, config.getConcurrentMaxSessons());
        assertEquals("/EgovContent.do", config.getConcurrentExpiredUrl());
        assertFalse(config.isErrorIfMaximumExceeded());
        assertEquals("/EgovContent.do", config.getDefaultTargetUrl());
        assertTrue(config.isAlwaysUseDefaultTargetUrl());
        assertTrue(config.isSniff());
        assertEquals("SAMEORIGIN", config.getXframeOptions());
        assertTrue(config.isXssProtection());
        assertFalse(config.isCacheControl());
        assertTrue(config.isCsrf());
        assertEquals("/egovCSRFAccessDenied.do", config.getCsrfAccessDeniedUrl());

        assertNotNull(config.getSqlHierarchicalRoles());
        assertTrue(config.getSqlHierarchicalRoles().contains("ROLESHIERARCHY"));
        assertNotNull(config.getSqlRolesAndUrl());
        assertTrue(config.getSqlRolesAndUrl().contains("ROLES") && config.getSqlRolesAndUrl().contains("AUTHROLES"));

        String permitAllList = config.getPermitAllList();
        assertNotNull(permitAllList);
        assertTrue(permitAllList.contains("/css/**"));
        assertTrue(permitAllList.contains("/js/**"));
        assertTrue(permitAllList.contains("/uat/uia/**"));
        assertTrue(permitAllList.contains("/index.do"));
        assertTrue(permitAllList.contains("/EgovContent.do"));
        assertTrue(permitAllList.contains("/sec/ram/accessDenied.do"));
    }

    @Test
    public void testPermitAllListFromPropertiesConfig() {
        String permitAllList = config.getPermitAllList();

        assertNotNull(permitAllList, "permitAllList가 null입니다");
        assertFalse(permitAllList.trim().isEmpty(), "permitAllList가 비어있습니다");

        String[] patterns = permitAllList.split(",");
        assertTrue(patterns.length > 0, "permitAllList 패턴이 없습니다");

        List<String> patternList = Arrays.asList(patterns);
        List<String> expectedPatterns = Arrays.asList(
                "/css/**", "/js/**", "/images/**", "/resource/**",
                "/public/**", "/uat/uia/**", "/index.do", "/EgovContent.do", "/sec/ram/accessDenied.do"
        );

        for (String expectedPattern : expectedPatterns) {
            boolean found = patternList.stream()
                    .anyMatch(pattern -> pattern.trim().equals(expectedPattern));
            assertTrue(found, "예상 패턴 '" + expectedPattern + "'이 permitAllList에 없습니다");
        }
    }

    @Test
    public void testAnonymousUserHandling() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        securityFilterChain.doFilter(request("GET", "/index.do"), response, (request, result) -> {
            assertFalse(EgovUserDetailsHelper.isAuthenticated());
            assertEquals("anonymousUser", EgovUserDetailsHelper.getAuthenticatedUser());
            assertTrue(EgovUserDetailsHelper.getAuthorities().contains("ROLE_ANONYMOUS"));
            response.setStatus(204);
        });
        assertEquals(204, response.getStatus());
        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }
}
