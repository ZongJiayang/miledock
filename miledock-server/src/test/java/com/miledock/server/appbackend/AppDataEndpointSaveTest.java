package com.miledock.server.appbackend;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.miledock.framework.web.exception.GlobalExceptionHandler;
import com.miledock.module.appbackend.controller.client.data.AppDataController;
import com.miledock.module.appbackend.controller.client.data.vo.AppDataEndpointRespVO;
import com.miledock.module.appbackend.controller.client.data.vo.AppDataEndpointSaveReqVO;
import com.miledock.module.appbackend.service.data.AppDataEndpointService;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/** 验证接口草稿保存的请求体校验和错误响应。 */
class AppDataEndpointSaveTest {
    private static final String REQUEST = """
            {
              "centerCode": "app-existing",
              "endpointCode": "%s",
              "name": "保存订单",
              "tableCode": "orders",
              "op": "INSERT_MANY",
              "config": {"allowFields": ["quantity"]}
            }
            """;

    private final AppDataEndpointService endpoints = mock(AppDataEndpointService.class);
    private final MockMvc mvc = MockMvcBuilders
            .standaloneSetup(new AppDataController(null, endpoints, null, null))
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    /** 非法标识返回字段提示，且不会进入保存逻辑。 */
    @Test
    void reportsInvalidEndpointCode() throws Exception {
        mvc.perform(post("/clientApi/appData/endpoint/save")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(REQUEST.formatted("save_orders")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.msg").value("接口标识须以小写英文字母开头，仅含英文字母和数字，最多 48 个字符"));
        verifyNoInteractions(endpoints);
    }

    /** 合法草稿完整传入服务层并返回保存结果。 */
    @Test
    void savesValidDraft() throws Exception {
        when(endpoints.save(any())).thenAnswer(invocation -> {
            AppDataEndpointSaveReqVO request = invocation.getArgument(0);
            return new AppDataEndpointRespVO(request.endpointCode(), request.name(),
                    request.tableCode(), request.op(), request.config(), null, "DRAFT", null);
        });
        mvc.perform(post("/clientApi/appData/endpoint/save")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(REQUEST.formatted("saveOrders")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.endpointCode").value("saveOrders"))
                .andExpect(jsonPath("$.data.draftConfig.allowFields[0]").value("quantity"));
    }
}
