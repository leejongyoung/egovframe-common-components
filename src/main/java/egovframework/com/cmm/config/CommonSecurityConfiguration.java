package egovframework.com.cmm.config;

import org.egovframe.rte.fdl.security.config.EgovIdSaltSha256PasswordEncoder;
import org.egovframe.rte.fdl.security.config.EgovSecurityConfig;
import org.egovframe.rte.fdl.security.config.EgovSecurityConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.access.hierarchicalroles.RoleHierarchy;
import org.springframework.security.access.hierarchicalroles.RoleHierarchyAuthoritiesMapper;
import org.springframework.security.access.hierarchicalroles.RoleHierarchyImpl;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;

/** 실행환경 5.1의 JDBC·URL 권한 설정을 유지하면서 Security 7의 생성자를 사용합니다. */
@Configuration
public class CommonSecurityConfiguration extends EgovSecurityConfiguration {

	@Bean
	@Override
	public RoleHierarchy roleHierarchy(EgovSecurityConfig config) {
		return RoleHierarchyImpl.fromHierarchy(hierarchyStrings(config));
	}

	@Bean
	@Override
	public AuthenticationManager authenticationManager(EgovSecurityConfig config, PasswordEncoder encoder) {
		UserDetailsService users = jdbcUserService(config);
		DaoAuthenticationProvider provider;
		if (encoder instanceof EgovIdSaltSha256PasswordEncoder salted) {
			provider = new DaoAuthenticationProvider(users) {
				@Override
				protected void additionalAuthenticationChecks(UserDetails user, UsernamePasswordAuthenticationToken token) {
					Object credentials = token.getCredentials();
					if (credentials == null || !salted.matches(credentials.toString(), user.getPassword(), user.getUsername())) {
						throw new BadCredentialsException(messages.getMessage(
								"AbstractUserDetailsAuthenticationProvider.badCredentials", "Bad credentials"));
					}
				}
			};
		} else {
			provider = new DaoAuthenticationProvider(users);
			provider.setPasswordEncoder(encoder);
		}
		provider.setAuthoritiesMapper(new RoleHierarchyAuthoritiesMapper(roleHierarchy(config)));
		return new ProviderManager(provider);
	}
}
