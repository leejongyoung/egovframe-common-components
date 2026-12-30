package egovframework.com.security;

import egovframework.com.sec.security.filter.EgovCsrfSecurityConfig;
import egovframework.com.sec.security.web.EgovCsrfControllerAdvice;
import egovframework.com.security.config.EgovSecurityTestConfig;
import egovframework.com.uat.uia.filter.EgovSpringSecurityLogoutFilter;
import jakarta.annotation.Resource;
import jakarta.servlet.Filter;
import org.egovframe.rte.fdl.security.config.EgovSecurityConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.ContextHierarchy;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.test.context.web.WebAppConfiguration;

import static org.junit.jupiter.api.Assertions.*;

@ExtendWith(SpringExtension.class)
@WebAppConfiguration
@ContextHierarchy({
        @ContextConfiguration(classes = EgovSecurityTestConfig.class),
        @ContextConfiguration(classes = { EgovCsrfSecurityConfig.class, EgovCsrfControllerAdvice.class })
})
class EgovServletSecurityTest {

    private static final String LOGOUT = "/uat/uia/actionLogout.do";

    @Autowired
    private EgovSecurityConfig config;

    @Autowired
    private EgovSpringSecurityLogoutFilter logoutFilter;

    @Resource(name = "springSecurityFilterChain")
    private Filter securityFilterChain;

    @Resource(name = "egovCsrfTokenAttributeFilter")
    private Filter csrfTokenFilter;

    @Autowired
    private EgovCsrfControllerAdvice advice;

    @Autowired
    private AuthenticationManager authenticationManager;

    @Autowired
    private SecurityContextRepository contextRepository;

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void forwardedLoginFormProvidesAMaskedTokenAcceptedByTheSecurityChain() throws Exception {
        MockHttpSession session = new MockHttpSession();
        CsrfToken rendered = renderToken(session);
        MockHttpServletRequest forward = request("POST", "/app", config.getLoginUrl(), session);
        CsrfToken raw = new HttpSessionCsrfTokenRepository().loadToken(forward);
        assertNotEquals(raw.getToken(), rendered.getToken());

        CsrfToken retry = advice.csrfToken(forward, new MockHttpServletResponse());
        assertNotEquals(raw.getToken(), retry.getToken());
        assertNotEquals(rendered.getToken(), retry.getToken());
        assertSame(retry, forward.getAttribute("_csrf"));

        MockHttpServletRequest post = request("POST", "/app", "/index.do", session);
        post.setParameter(retry.getParameterName(), retry.getToken());
        MockFilterChain chain = new MockFilterChain();
        securityFilterChain.doFilter(post, new MockHttpServletResponse(), chain);
        assertNotNull(chain.getRequest());

        MockHttpServletRequest unmasked = request("POST", "/app", "/index.do", session);
        unmasked.setParameter(raw.getParameterName(), raw.getToken());
        MockHttpServletResponse denied = new MockHttpServletResponse();
        chain = new MockFilterChain();
        securityFilterChain.doFilter(unmasked, denied, chain);
        assertNull(chain.getRequest());
        assertEquals(403, denied.getStatus());
        assertEquals(config.getCsrfAccessDeniedUrl(), denied.getForwardedUrl());
    }

    @ParameterizedTest
    @ValueSource(strings = { "", "/app" })
    void logoutRejectsMissingRawAndOtherSessionTokensAndOnlyEndsTheSubmittingSession(String contextPath) throws Exception {
        MockHttpSession user = authenticatedSession("user");
        MockHttpSession admin = authenticatedSession("admin");
        CsrfToken userToken = renderToken(user);
        CsrfToken adminToken = renderToken(admin);
        MockHttpServletRequest missing = request("POST", contextPath, LOGOUT, user);
        assertEquals(403, logout(missing).getStatus());
        MockHttpServletRequest raw = request("POST", contextPath, LOGOUT, user);
        raw.setParameter(userToken.getParameterName(), new HttpSessionCsrfTokenRepository().loadToken(raw).getToken());
        assertEquals(403, logout(raw).getStatus());
        MockHttpServletRequest other = request("POST", contextPath, LOGOUT, user);
        other.setParameter(userToken.getParameterName(), adminToken.getToken());
        assertEquals(403, logout(other).getStatus());
        assertSessionUser(user, "user");
        assertSessionUser(admin, "admin");

        MockHttpServletRequest post = request("POST", contextPath, LOGOUT, user);
        post.setParameter(userToken.getParameterName(), userToken.getToken());
        MockHttpServletResponse response = logout(post);
        assertEquals(contextPath + config.getLogoutSuccessUrl(), response.getRedirectedUrl());
        assertTrue(user.isInvalid());
        assertNull(post.getSession(false));
        assertSessionUser(admin, "admin");

        MockHttpServletRequest ajax = request("POST", contextPath, LOGOUT + ";jsessionid=1", admin);
        ajax.addHeader(adminToken.getHeaderName(), adminToken.getToken());
        assertEquals(contextPath + config.getLogoutSuccessUrl(), logout(ajax).getRedirectedUrl());
        assertTrue(admin.isInvalid());
    }

    @Test
    void configuredSecurityLogoutAlsoAcceptsTheTokenExposedByTheApplicationFilter() throws Exception {
        MockHttpSession session = authenticatedSession("user");
        renderToken(session);
        MockHttpServletRequest forward = request("POST", "/app", config.getLoginUrl(), session);
        csrfTokenFilter.doFilter(forward, new MockHttpServletResponse(), new MockFilterChain());
        CsrfToken token = assertInstanceOf(CsrfToken.class, forward.getAttribute("_csrf"));

        MockHttpServletRequest post = request("POST", "/app", config.getLogoutUrl(), session);
        post.setParameter(token.getParameterName(), token.getToken());
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        logoutFilter.doFilter(post, response, (req, res) -> securityFilterChain.doFilter(req, res, chain));
        assertNull(chain.getRequest());
        assertTrue(session.isInvalid());
        assertEquals("/app" + config.getLogoutSuccessUrl(), response.getRedirectedUrl());
    }

    @Test
    void disabledCsrfDoesNotExposeSessionTokensOrRequireThemForLogout() throws Exception {
        EgovSecurityConfig disabled = new EgovSecurityConfig();
        disabled.setCsrf(false);
        disabled.setLogoutSuccessUrl("signed-out.do");
        try (var context = new AnnotationConfigApplicationContext()) {
            context.registerBean("egovSecurityConfig", EgovSecurityConfig.class, () -> disabled);
            context.register(EgovSpringSecurityLogoutFilter.class, EgovCsrfControllerAdvice.class);
            context.refresh();

            MockHttpSession session = new MockHttpSession();
            renderToken(session);
            MockHttpServletRequest post = request("POST", "/app", LOGOUT, session);
            MockHttpServletResponse response = new MockHttpServletResponse();
            new EgovCsrfSecurityConfig().egovCsrfTokenAttributeFilter(disabled)
                    .doFilter(post, response, new MockFilterChain());
            assertNull(post.getAttribute("_csrf"));
            assertNull(context.getBean(EgovCsrfControllerAdvice.class).csrfToken(post, response));
            context.getBean(EgovSpringSecurityLogoutFilter.class).doFilter(post, response, new MockFilterChain());
            assertTrue(session.isInvalid());
            assertEquals("/app/signed-out.do", response.getRedirectedUrl());
        }
    }

    @Test
    void logoutRequiresPostAndMatchesTheApplicationPathOnly() throws Exception {
        MockHttpSession session = new MockHttpSession();
        MockHttpServletResponse response = logout(request("GET", "/app", LOGOUT, session));
        assertEquals(405, response.getStatus());
        assertEquals("POST", response.getHeader("Allow"));
        MockFilterChain chain = new MockFilterChain();
        logoutFilter.doFilter(request("POST", "/app", LOGOUT + ";v=1/other", session),
                new MockHttpServletResponse(), chain);
        assertNotNull(chain.getRequest());
        assertFalse(session.isInvalid());
    }

    @Test
    void forwardAndLogoutDoNotRecreateAnExpiredSession() throws Exception {
        MockHttpServletRequest forward = request("POST", "/app", config.getLoginUrl(), null);
        assertNull(advice.csrfToken(forward, new MockHttpServletResponse()));
        assertNull(forward.getSession(false));
        MockHttpServletRequest post = request("POST", "/app", LOGOUT, null);
        assertEquals("/app" + config.getLogoutSuccessUrl(), logout(post).getRedirectedUrl());
        assertNull(post.getSession(false));
    }

    private MockHttpSession authenticatedSession(String username) {
        MockHttpSession session = new MockHttpSession();
        var authentication = authenticationManager.authenticate(new UsernamePasswordAuthenticationToken(username, "1"));
        contextRepository.saveContext(new SecurityContextImpl(authentication),
                request("GET", "/app", "/index.do", session), new MockHttpServletResponse());
        return session;
    }

    private void assertSessionUser(MockHttpSession session, String username) throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        securityFilterChain.doFilter(request("GET", "/app", "/sample/detail", session), response,
                (req, res) -> res.getWriter().write(SecurityContextHolder.getContext().getAuthentication().getName()));
        assertEquals(username, response.getContentAsString());
        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    private CsrfToken renderToken(MockHttpSession session) throws Exception {
        MockHttpServletRequest page = request("GET", "/app", "/index.do", session);
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain view = new MockFilterChain();
        securityFilterChain.doFilter(page, response, (req, res) -> csrfTokenFilter.doFilter(req, res, view));
        assertNotNull(view.getRequest());
        CsrfToken token = assertInstanceOf(CsrfToken.class, page.getAttribute("_csrf"));
        assertSame(token, page.getAttribute(CsrfToken.class.getName()));
        assertSame(token, advice.csrfToken(page, response));
        return token;
    }

    private MockHttpServletResponse logout(MockHttpServletRequest request) throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        logoutFilter.doFilter(request, response, chain);
        assertNull(chain.getRequest());
        return response;
    }

    private static MockHttpServletRequest request(String method, String contextPath, String path, MockHttpSession session) {
        MockHttpServletRequest request = new MockHttpServletRequest(method, contextPath + path);
        request.setContextPath(contextPath);
        request.setServletPath(path);
        request.setSession(session);
        return request;
    }
}
