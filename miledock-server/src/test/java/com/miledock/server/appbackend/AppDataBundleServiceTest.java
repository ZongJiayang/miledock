package com.miledock.server.appbackend;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.miledock.framework.common.exception.ServiceException;
import com.miledock.module.appbackend.controller.client.data.vo.AppDataBundleImportReqVO;
import com.miledock.module.appbackend.controller.client.data.vo.AppDataBundleImportRespVO;
import com.miledock.module.appbackend.controller.client.data.vo.AppDataEndpointSaveReqVO;
import com.miledock.module.appbackend.controller.client.data.vo.AppDataTableImportReqVO;
import com.miledock.module.appbackend.dal.dataobject.AppDataTableDO;
import com.miledock.module.appbackend.dal.mapper.AppDataEndpointMapper;
import com.miledock.module.appbackend.dal.mapper.AppDataTableMapper;
import com.miledock.module.appbackend.enums.EndpointOp;
import com.miledock.module.appbackend.framework.AppDataAccess;
import com.miledock.module.appbackend.service.data.AppDataBundleService;
import com.miledock.module.appbackend.service.data.AppDataEndpointService;
import com.miledock.module.appbackend.service.data.AppDataTableService;
import com.miledock.module.appbackend.service.data.endpoint.EndpointValidator;
import com.miledock.module.appbackend.service.data.model.TableSchema;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.util.List;

/** 覆盖 AI 导入的资源写入顺序、精度和重复导入约束。 */
class AppDataBundleServiceTest {
    private static final String TABLE = """
            {"tableCode":"orders","fields":[{"name":"quantity","type":"INTEGER","required":true}]}
            """;
    private static final String DRAFT = """
            {"endpointCode":"saveOrders","name":"保存订单","tableCode":"orders","op":"INSERT_MANY",
             "config":{"allowFields":["quantity"],"defaults":{"quantity":999999999999999999}}}
            """;
    private static final ValidatorFactory VALIDATION = Validation.buildDefaultValidatorFactory();

    private final AppDataAccess access = mock(AppDataAccess.class);
    private final AppDataTableMapper tables = mock(AppDataTableMapper.class);
    private final AppDataEndpointMapper endpoints = mock(AppDataEndpointMapper.class);
    private final AppDataTableService tableService = mock(AppDataTableService.class);
    private final AppDataEndpointService endpointService = mock(AppDataEndpointService.class);
    private final JsonMapper json = new JsonMapper();
    private final AppDataBundleService bundle = new AppDataBundleService(
            access, tables, endpoints, tableService, endpointService, VALIDATION.getValidator(), json);

    /** 模拟当前账号下已锁定的应用。 */
    @BeforeEach
    void setUp() {
        when(access.ownerId()).thenReturn(7L);
        when(tables.ensureApplication(eq(7L), eq("app-orders"), anyString(), eq("订单应用"))).thenReturn(11L);
    }

    /** 释放校验器工厂。 */
    @AfterAll
    static void closeValidation() {
        VALIDATION.close();
    }

    /** 同包接口能引用刚导入的数据表，大整数默认值保持精确。 */
    @Test
    void importsTableBeforeDraft() {
        AppDataTableDO importedTable = new AppDataTableDO();
        importedTable.setId(12L);
        importedTable.setStatus(1);
        when(tables.findByCode(11L, "orders")).thenReturn(null, importedTable);

        String payload = """
                {"version":1,"tables":[%s],"endpoints":[%s]}
                """.formatted(TABLE, DRAFT);
        AppDataBundleImportRespVO result = bundle.importBundle(new AppDataBundleImportReqVO("app-orders", "订单应用", payload));

        assertEquals(List.of("orders"), result.tableCodes());
        assertEquals(List.of("saveOrders"), result.endpointCodes());
        InOrder writes = inOrder(tableService, endpointService);
        writes.verify(tableService).importSchema(any(AppDataTableImportReqVO.class));
        ArgumentCaptor<AppDataEndpointSaveReqVO> draft = ArgumentCaptor.forClass(AppDataEndpointSaveReqVO.class);
        writes.verify(endpointService).save(draft.capture());
        assertEquals(new BigDecimal("999999999999999999"),
                draft.getValue().config().path("defaults").path("quantity").decimalValue());
        new EndpointValidator().validate(draft.getValue().config(), EndpointOp.INSERT_MANY,
                TableSchema.parse(json.readTree(TABLE), null));
    }

    /** 相同表定义可以重复导入，同名不同定义提示冲突并保持现有表。 */
    @Test
    void reusesMatchingSchemaAndRejectsConflicts() {
        AppDataTableDO existing = new AppDataTableDO();
        existing.setStatus(1);
        existing.setSchemaJson(TABLE);
        when(tables.findByCode(11L, "orders")).thenReturn(existing);

        String payload = """
                {"version":1,"tables":[%s],"endpoints":[]}
                """.formatted(TABLE);
        assertEquals(List.of("orders"),
                bundle.importBundle(new AppDataBundleImportReqVO("app-orders", "订单应用", payload)).tableCodes());

        ServiceException error = assertThrows(ServiceException.class, () -> bundle.importBundle(
                new AppDataBundleImportReqVO("app-orders", "订单应用", payload.replace("quantity", "amount"))));
        assertEquals(409, error.error().code());
        verifyNoInteractions(tableService, endpointService);
    }

    /** 重复 JSON 属性在任何资源写入前被拒绝。 */
    @Test
    void rejectsDuplicateJsonProperties() {
        String payload = """
                {"version":1,"version":1,"tables":[%s],"endpoints":[]}
                """.formatted(TABLE);
        ServiceException error = assertThrows(ServiceException.class,
                () -> bundle.importBundle(new AppDataBundleImportReqVO("app-orders", "订单应用", payload)));
        assertEquals(400, error.error().code());
        verifyNoInteractions(tables, tableService, endpointService);
    }
}
