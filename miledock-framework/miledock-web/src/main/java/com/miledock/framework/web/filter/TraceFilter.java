package com.miledock.framework.web.filter;

import jakarta.servlet.*;
import jakarta.servlet.http.*;

import lombok.extern.slf4j.Slf4j;

import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerMapping;

import java.io.IOException;
import java.util.UUID;

/** 每次请求分配独立追踪号，仅记录请求方法、路由和状态。 */
@Component
@Slf4j
public class TraceFilter extends OncePerRequestFilter {
    protected void doFilterInternal(
            HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        String id = UUID.randomUUID().toString();
        res.setHeader("X-Trace-Id", id);
        long start = System.nanoTime();
        try (MDC.MDCCloseable ignored = MDC.putCloseable("traceId", id)) {
            chain.doFilter(req, res);
            log.info(
                    "{} {} {} {}ms",
                    req.getMethod(),
                    req.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE),
                    res.getStatus(),
                    (System.nanoTime() - start) / 1000000);
        }
    }
}
