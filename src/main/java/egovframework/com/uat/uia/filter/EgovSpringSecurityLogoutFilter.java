package egovframework.com.uat.uia.filter;

import java.io.IOException;

import org.egovframe.rte.fdl.security.config.EgovSecurityConfig;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import egovframework.com.cmm.service.EgovProperties;
import jakarta.annotation.Resource;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Component("egovSpringSecurityLogoutFilter")
public class EgovSpringSecurityLogoutFilter extends OncePerRequestFilter {

	private static final PathPatternRequestMatcher ACTION_LOGOUT = PathPatternRequestMatcher.withDefaults()
			.matcher("/uat/uia/actionLogout.do");
	private static final String DEFAULT_LOGOUT_SUCCESS_URL = "/uat/uia/egovLoginUsr.do";

	private final CsrfFilter csrfFilter = new CsrfFilter(new HttpSessionCsrfTokenRepository());
	private final SecurityContextLogoutHandler logoutHandler = new SecurityContextLogoutHandler();

	@Resource(name = "egovSecurityConfig")
	private EgovSecurityConfig egovSecurityConfig;

	@Override
	protected boolean shouldNotFilter(HttpServletRequest request) {
		return !ACTION_LOGOUT.matches(request) || !"security".equals(EgovProperties.getProperty("Globals.Auth").trim());
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
			throws ServletException, IOException {

		// 로그아웃은 POST 요청만 처리합니다.
		if (!"POST".equalsIgnoreCase(request.getMethod())) {
			response.setHeader("Allow", "POST");
			response.sendError(HttpServletResponse.SC_METHOD_NOT_ALLOWED);
			return;
		}

		// 이 필터는 springSecurityFilterChain보다 먼저 실행되므로 같은 방식으로 CSRF 토큰을 검증합니다.
		if (request.getSession(false) != null && egovSecurityConfig.isCsrf()) {
			csrfFilter.doFilter(request, response, (req, res) -> logout(request, response));
			return;
		}
		logout(request, response);
	}

	private void logout(HttpServletRequest request, HttpServletResponse response) throws IOException {
		logoutHandler.logout(request, response, null);
		response.sendRedirect(request.getContextPath() + resolveLogoutSuccessUrl());
	}

	private String resolveLogoutSuccessUrl() {
		String logoutSuccessUrl = egovSecurityConfig.getLogoutSuccessUrl();
		if (!StringUtils.hasText(logoutSuccessUrl)) {
			logoutSuccessUrl = DEFAULT_LOGOUT_SUCCESS_URL;
		}
		return logoutSuccessUrl.startsWith("/") ? logoutSuccessUrl : "/" + logoutSuccessUrl;
	}

}
