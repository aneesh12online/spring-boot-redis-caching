package dev.bookshelf.ch15;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Configuration
class RateLimitInterceptor implements HandlerInterceptor, WebMvcConfigurer {

    private final RateLimiter limiter;

    RateLimitInterceptor(RateLimiter limiter) {
        this.limiter = limiter;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(this).addPathPatterns("/search");
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        var decision = limiter.take(request.getRemoteAddr(), 5, 1);
        response.setHeader("X-RateLimit-Remaining", "" + decision.remaining());
        if (!decision.allowed()) {
            response.setStatus(429);
            response.setHeader("Retry-After", "" + Math.max(1, (decision.retryAfter().toMillis() + 999) / 1000));
        }
        return decision.allowed();
    }
}
