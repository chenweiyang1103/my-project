package com.exam.filter;

import javax.servlet.Filter;
import javax.servlet.FilterChain;
import javax.servlet.FilterConfig;
import javax.servlet.ServletException;
import javax.servlet.ServletRequest;
import javax.servlet.ServletResponse;
import javax.servlet.annotation.WebFilter;
import java.io.IOException;

/**
 * 全局编码过滤器
 * 统一设置请求/响应编码为 UTF-8，避免中文乱码
 */
@WebFilter("/*")
public class EncodingFilter implements Filter {

    @Override
    public void init(FilterConfig filterConfig) throws ServletException {
    }

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        request.setCharacterEncoding("UTF-8");
        response.setCharacterEncoding("UTF-8");
        // 只对 HTML 请求设置 ContentType，避免覆盖 CSS/JS 等静态资源的 MIME 类型
        // Servlet 容器会自动根据文件扩展名设置正确的 ContentType
        chain.doFilter(request, response);
    }

    @Override
    public void destroy() {
    }
}
