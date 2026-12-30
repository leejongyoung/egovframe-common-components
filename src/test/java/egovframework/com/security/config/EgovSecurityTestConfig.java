package egovframework.com.security.config;

import egovframework.com.security.web.CategoryController;
import egovframework.com.uat.uia.filter.EgovSpringSecurityLogoutFilter;
import org.egovframe.rte.fdl.security.config.EgovSecurityConfiguration;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;

@Configuration(proxyBeanMethods = false)
@EnableMethodSecurity
@Import({ EgovSecurityTestDatasource.class, EgovSecurityConfiguration.class,
        EgovSpringSecurityLogoutFilter.class, CategoryController.class })
public class EgovSecurityTestConfig {
}
