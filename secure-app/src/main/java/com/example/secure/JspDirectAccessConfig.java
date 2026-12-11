package com.example.secure;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.Filter;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 방어 8 (심층 방어): 브라우저가 *.jsp / *.jspx 를 직접 요청하면 404 로 끊는다.
 *
 * 컨트롤러가 뷰(/WEB-INF/views/*.jsp)로 넘기는 것은 FORWARD 디스패치라서 이 필터에 걸리지 않는다.
 * 따라서 화면은 정상 동작하고, 만에 하나 웹 루트에 JSP 파일이 놓이더라도 외부에서 실행시킬 수 없다.
 */
@Configuration
public class JspDirectAccessConfig {

    @Bean
    public FilterRegistrationBean<Filter> blockDirectJspAccess() {
        Filter filter = (request, response, chain) ->
                ((HttpServletResponse) response).sendError(HttpServletResponse.SC_NOT_FOUND);

        FilterRegistrationBean<Filter> registration = new FilterRegistrationBean<>(filter);
        registration.addUrlPatterns("*.jsp", "*.jspx");
        registration.setDispatcherTypes(DispatcherType.REQUEST);   // 직접 요청에만 적용
        return registration;
    }
}
