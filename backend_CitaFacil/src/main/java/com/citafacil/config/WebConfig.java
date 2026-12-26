package com.citafacil.config;

import com.citafacil.admin.AdminActionInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final AdminActionInterceptor adminActions;

    public WebConfig(AdminActionInterceptor adminActions) {
        this.adminActions = adminActions;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(adminActions).addPathPatterns("/api/**");
    }
}
