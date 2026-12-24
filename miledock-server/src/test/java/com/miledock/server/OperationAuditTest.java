package com.miledock.server;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import com.miledock.framework.common.result.CommonResult;
import com.miledock.framework.log.annotation.OperationLog;
import com.miledock.framework.log.aspect.OperationAspect;
import com.miledock.framework.log.model.OperationRecord;
import com.miledock.framework.web.filter.TraceFilter;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

import jakarta.servlet.ServletException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.aop.aspectj.annotation.AspectJProxyFactory;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.List;

/** 从实际 MVC 方法验证默认规则、覆盖和审计摘要。 */
class OperationAuditTest {
    private final List<OperationRecord> records = new ArrayList<>();
    private MockMvc mvc;

    @BeforeEach
    void setup() {
        AspectJProxyFactory factory = new AspectJProxyFactory(new AuditController());
        factory.setProxyTargetClass(true);
        factory.addAspect(new OperationAspect(() -> 19L, records::add));
        AuditController controller = factory.getProxy();
        mvc = MockMvcBuilders.standaloneSetup(controller).addFilters(new TraceFilter()).build();
    }

    @Test
    void adminWritesAreLoggedOnceWithDocumentation() throws Exception {
        MockHttpServletResponse post =
                mvc.perform(
                                post("/admin-api/audit")
                                        .contentType("text/plain")
                                        .content("secret body")
                                        .param("token", "secret query")
                                        .header("Authorization", "secret authorization")
                                        .header("Cookie", "secret cookie")
                                        .header("X-Forwarded-For", "192.0.2.10"))
                        .andReturn()
                        .getResponse();
        mvc.perform(put("/admin-api/audit"));
        mvc.perform(delete("/admin-api/audit").param("id", "7"));
        mvc.perform(patch("/admin-api/audit"));
        mvc.perform(get("/admin-api/audit"));

        assertEquals(
                List.of("POST", "PUT", "DELETE", "PATCH"),
                records.stream().map(OperationRecord::method).toList());
        OperationRecord first = records.getFirst();
        assertAll(
                () -> assertEquals("测试审计", first.module()),
                () -> assertEquals("创建记录", first.action()),
                () -> assertEquals(19L, first.userId()),
                () -> assertEquals("127.0.0.1", first.ip()),
                () -> assertEquals(post.getHeader("X-Trace-Id"), first.traceId()),
                () -> assertTrue(first.success()),
                () -> assertEquals("POST /admin-api/audit", first.requestInfo()),
                () -> assertFalse(first.toString().contains("secret")),
                () -> assertEquals("put", records.get(1).action()),
                () -> assertEquals("DELETE /admin-api/audit id=7", records.get(2).requestInfo()));
    }

    @Test
    void explicitRulesSupportGetOverrideAndDisablingDefaults() throws Exception {
        mvc.perform(get("/admin-api/audit/export").param("token", "secret query"));
        mvc.perform(post("/admin-api/audit/quiet"));
        assertEquals(1, records.size());
        OperationRecord record = records.getFirst();
        assertEquals("单独审计", record.module());
        assertEquals("导出摘要", record.action());
        assertNull(record.requestInfo());
        assertEquals(0, record.responseCode());
        assertFalse(record.toString().contains("secret response"));
    }

    @Test
    void exceptionsAndBusinessErrorsAreAudited() throws Exception {
        assertThrows(ServletException.class, () -> mvc.perform(post("/admin-api/audit/throws")));
        mvc.perform(post("/admin-api/audit/fails"));
        assertEquals(2, records.size());
        assertTrue(records.stream().noneMatch(OperationRecord::success));
        assertTrue(records.stream().noneMatch(record -> record.toString().contains("secret")));
    }

    @Test
    void auditWriteFailureDoesNotFailTheBusinessRequest() throws Exception {
        AspectJProxyFactory factory = new AspectJProxyFactory(new AuditController());
        factory.addAspect(
                new OperationAspect(
                        () -> 19L,
                        record -> {
                            throw new IllegalStateException();
                        }));
        AuditController controller = factory.getProxy();
        MockMvc failedStoreMvc = MockMvcBuilders.standaloneSetup(controller).build();
        assertEquals(
                200,
                failedStoreMvc
                        .perform(
                                post("/admin-api/audit")
                                        .contentType("text/plain")
                                        .content("request"))
                        .andReturn()
                        .getResponse()
                        .getStatus());
    }

    @RestController
    @Tag(name = "测试审计")
    @RequestMapping("/admin-api/audit")
    static class AuditController {
        @PostMapping
        @Operation(summary = "创建记录")
        public CommonResult<String> create(@RequestBody String body) {
            return CommonResult.success(body);
        }

        @PutMapping
        public CommonResult<Boolean> put() {
            return CommonResult.success(true);
        }

        @DeleteMapping
        public CommonResult<Boolean> delete(
                @RequestParam @jakarta.validation.constraints.Positive long id) {
            return CommonResult.success(id > 0);
        }

        @PatchMapping
        public CommonResult<Boolean> patch() {
            return CommonResult.success(true);
        }

        @GetMapping
        public CommonResult<Boolean> get() {
            return CommonResult.success(true);
        }

        @GetMapping("/export")
        @Operation(summary = "原始文档名称")
        @OperationLog(
                module = "单独审计",
                action = "导出摘要",
                recordRequest = false,
                recordResponse = true)
        public CommonResult<String> export() {
            return CommonResult.success("secret response");
        }

        @PostMapping("/quiet")
        @OperationLog(enabled = false)
        public CommonResult<Boolean> quiet() {
            return CommonResult.success(true);
        }

        @PostMapping("/throws")
        public CommonResult<Boolean> thrown() {
            throw new IllegalStateException("secret exception");
        }

        @PostMapping("/fails")
        public CommonResult<Boolean> fails() {
            return new CommonResult<>(29, "secret error", false);
        }
    }
}
