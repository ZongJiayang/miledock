package com.miledock.server.app;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.miledock.framework.web.exception.GlobalExceptionHandler;
import com.miledock.module.app.controller.client.center.AppCenterController;
import com.miledock.module.app.controller.client.center.vo.CenterAppRespVO;
import com.miledock.module.app.dal.mapper.AppCenterMapper;
import com.miledock.module.app.service.center.AppCenterService;
import com.miledock.module.system.api.permission.PermissionApi;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import tools.jackson.databind.json.JsonMapper;

/** 覆盖应用资料接口的所有者范围、停用应用和图标校验。 */
class AppCenterProfileTest {
    private static final String PATH = "/clientApi/appCenter/update";
    private final AppCenterMapper apps = mock(AppCenterMapper.class);
    private final PermissionApi permissions = mock(PermissionApi.class);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new AppCenterController(
                    new AppCenterService(apps, () -> 12L, permissions, JsonMapper.builder().build())))
            .setControllerAdvice(new GlobalExceptionHandler()).build();

    @BeforeEach
    void enableAccount() {
        when(permissions.isEnabledUser(12L)).thenReturn(true);
    }

    @Test
    void updatesExistingCardWithoutChangingItsCodeOrStatus() throws Exception {
        when(apps.updateProfile(12L, "app-existing", "读书笔记", "日常书摘", null))
                .thenReturn(new CenterAppRespVO("app-existing", "读书笔记", "日常书摘",
                        "DISABLED", false, null, null, null, null));
        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content("""
                {"appCode":"app-existing","name":"  读书笔记  ","description":"  日常书摘  "}
                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.appCode").value("app-existing"))
                .andExpect(jsonPath("$.data.name").value("读书笔记"))
                .andExpect(jsonPath("$.data.status").value("DISABLED"));
    }

    @Test
    void reportsMissingOrUnownedApp() throws Exception {
        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content("""
                {"appCode":"app-other-owner","name":"读书笔记"}
                """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(404));
    }

    @Test
    void rejectsInvalidNameAndIconBeforeWriting() throws Exception {
        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content("""
                {"appCode":"app-existing","name":"  "}
                """))
                .andExpect(status().isBadRequest());
        mvc.perform(post(PATH).contentType(MediaType.APPLICATION_JSON).content("""
                {"appCode":"app-existing","name":"有效名称",
                 "appearance":{"type":"symbol","icon":"star","background":"bad"}}
                """))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(apps);
    }

    @Test
    void togglesStatusAndPublishForOwnedApp() throws Exception {
        when(apps.updateStatus(12L, "app-existing", "DISABLED"))
                .thenReturn(new CenterAppRespVO("app-existing", "读书笔记", null, "DISABLED",
                        true, null, null, null, null));
        mvc.perform(post("/clientApi/appCenter/updateStatus").contentType(MediaType.APPLICATION_JSON).content("""
                {"appCode":"app-existing","status":"DISABLED"}
                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("DISABLED"));
        when(apps.updatePublished(12L, "app-existing", true))
                .thenReturn(new CenterAppRespVO("app-existing", "读书笔记", null, "ENABLED",
                        true, null, null, null, null));
        mvc.perform(post("/clientApi/appCenter/publish").contentType(MediaType.APPLICATION_JSON).content("""
                {"appCode":"app-existing","published":true}
                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.published").value(true));
        mvc.perform(post("/clientApi/appCenter/updateStatus").contentType(MediaType.APPLICATION_JSON).content("""
                {"appCode":"app-existing","status":"UNKNOWN"}
                """))
                .andExpect(status().isBadRequest());
    }

    @Test
    void deletesOwnedAppAndReportsMissing() throws Exception {
        when(apps.deleteByOwnerAndCenter(12L, "app-existing")).thenReturn(1);
        mvc.perform(post("/clientApi/appCenter/delete").contentType(MediaType.APPLICATION_JSON).content("""
                {"appCode":"app-existing"}
                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value(true));
        mvc.perform(post("/clientApi/appCenter/delete").contentType(MediaType.APPLICATION_JSON).content("""
                {"appCode":"app-other-owner"}
                """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(404));
    }
}
