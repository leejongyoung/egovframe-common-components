package egovframework.com.sec.security.filter;

import java.io.IOException;
import java.util.List;

import org.egovframe.rte.fdl.security.config.EgovSecurityConfig;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.BeanIds;
import org.springframework.security.web.FilterChainProxy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;
import org.springframework.security.web.csrf.XorCsrfTokenRequestAttributeHandler;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Servlet ApplicationContext용 Spring Security 필터 체인 및 CSRF 토큰 노출 필터 구성.
 * <p>
 * Root Context의 {@link org.egovframe.rte.fdl.security.config.EgovSecurityConfiguration}에서
 * 생성한 {@link SecurityFilterChain}(CSRF 포함)을 {@link FilterChainProxy}로 노출하고,
 * {@code csrf=true}일 때 JSP/AJAX에서 사용할 CSRF 토큰을 {@code _csrf} 요청 속성으로 제공합니다.
 * </p>
 */
@Configuration
public class EgovCsrfSecurityConfig {

	private static final XorCsrfTokenRequestAttributeHandler CSRF_HANDLER = new XorCsrfTokenRequestAttributeHandler();

	@Bean(name = { BeanIds.SPRING_SECURITY_FILTER_CHAIN, BeanIds.FILTER_CHAIN_PROXY })
	public FilterChainProxy springSecurityFilterChain(SecurityFilterChain securityFilterChain) {
		return new FilterChainProxy(List.of(securityFilterChain));
	}

	@Bean(name = "egovCsrfTokenAttributeFilter")
	public Filter egovCsrfTokenAttributeFilter(EgovSecurityConfig egovSecurityConfig) {
		return new CsrfTokenAttributeFilter(egovSecurityConfig);
	}

	/**
	 * 로그인 실패 후 화면으로 전달된 요청처럼 필터 체인을 거치지 않은 경우에도
	 * 세션 토큰을 가려서 제공합니다. 저장된 토큰이 없으면 새 세션을 만들지 않습니다.
	 */
	public static CsrfToken maskedSessionToken(HttpServletRequest request, HttpServletResponse response,
			HttpSessionCsrfTokenRepository repository) {
		CsrfToken sessionToken = repository.loadToken(request);
		if (sessionToken == null) {
			return null;
		}
		CSRF_HANDLER.handle(request, response, () -> sessionToken);
		Object masked = request.getAttribute(CsrfToken.class.getName());
		return masked instanceof CsrfToken token ? token : null;
	}

	public static CsrfToken resolveCsrfToken(HttpServletRequest request, HttpServletResponse response,
			HttpSessionCsrfTokenRepository repository) {
		if (request.getAttribute("_csrf") instanceof CsrfToken token) {
			return token;
		}
		if (request.getAttribute(CsrfToken.class.getName()) instanceof CsrfToken token) {
			return token;
		}
		return maskedSessionToken(request, response, repository);
	}

	private static final class CsrfTokenAttributeFilter extends OncePerRequestFilter {

		private final EgovSecurityConfig egovSecurityConfig;
		private final HttpSessionCsrfTokenRepository csrfTokenRepository = new HttpSessionCsrfTokenRepository();

		private CsrfTokenAttributeFilter(EgovSecurityConfig egovSecurityConfig) {
			this.egovSecurityConfig = egovSecurityConfig;
		}

		@Override
		protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
				throws ServletException, IOException {

			if (egovSecurityConfig.isCsrf()) {
				exposeCsrfToken(request, response, csrfTokenRepository);
			}

			filterChain.doFilter(request, response);
		}

		private static void exposeCsrfToken(HttpServletRequest request, HttpServletResponse response, HttpSessionCsrfTokenRepository repository) {
			CsrfToken csrfToken = resolveCsrfToken(request, response, repository);
			if (csrfToken != null) {
				request.setAttribute("_csrf", csrfToken);
				request.setAttribute(csrfToken.getParameterName(), csrfToken);
				request.setAttribute(CsrfToken.class.getName(), csrfToken);
			}
		}

	}

}
