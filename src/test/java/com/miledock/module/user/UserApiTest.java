package com.miledock.module.user;

import com.miledock.common.pojo.PageParam;
import com.miledock.module.user.domain.User;
import com.miledock.module.user.domain.query.UserQuery;
import com.miledock.module.user.service.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class UserApiTest {
    private static final String USERS = "/api/v1/users";
    private MockMvc mvc;

    @Autowired
    UserService service;

    @BeforeEach
    void setup(@Autowired WebApplicationContext context) {
        mvc = MockMvcBuilders.webAppContextSetup(context).build();
    }

    @Test
    void createAndRead() throws Exception {
        var create = post(USERS).contentType("application/json")
                .content("""
                        {"username":"jane","displayName":" Jane "}
                        """);
        mvc.perform(create).andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.displayName").value("Jane"))
                .andExpect(jsonPath("$.data.status").value("ENABLED"));
        var user = service.getPage(new PageParam(), new UserQuery(null, null)).list().getFirst();
        mvc.perform(get(USERS + "/{id}", user.id())).andExpect(status().isOk())
                .andExpect(jsonPath("$.data.username").value("jane"))
                .andExpect(jsonPath("$.data.version").doesNotExist());
        mvc.perform(get(USERS + "/{id}", java.util.UUID.randomUUID())).andExpect(status().isNotFound());
        mvc.perform(create).andExpect(status().isConflict()).andExpect(jsonPath("$.code").value(409));
    }

    @Test
    void filtersBeforePagingAndPreservesTotal(@Autowired JdbcTemplate jdbc) throws Exception {
        service.create("alex", "Alex");
        service.create("alan", "Alan");
        service.create("lee", "Lee");
        service.create("albert", "Albert");
        jdbc.update("UPDATE md_user SET status='DISABLED' WHERE username='albert'");
        mvc.perform(get(USERS + "/page?username=al&status=ENABLED&pageNo=2&pageSize=1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.list.length()").value(1))
                .andExpect(jsonPath("$.data.list[0].username").value("alex"));
        mvc.perform(get(USERS + "/page?pageNo=10&pageSize=1"))
                .andExpect(jsonPath("$.data.total").value(4))
                .andExpect(jsonPath("$.data.list").isEmpty());

        var page = new PageParam();
        page.setPageSize(PageParam.PAGE_SIZE_NONE);
        var all = service.getPage(page, new UserQuery("al", null));
        assertThat(all.total()).isEqualTo(3);
        assertThat(all.list()).extracting(User::username).containsExactly("alan", "albert", "alex");
    }

    @Test
    void defaultsToTenRowsAndAcceptsMaximumSize() throws Exception {
        for (int i = 0; i < 11; i++) {
            service.create("user" + i, "User " + i);
        }
        mvc.perform(get(USERS + "/page"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(11))
                .andExpect(jsonPath("$.data.list.length()").value(10));
        mvc.perform(get(USERS + "/page?pageSize=200"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.list.length()").value(11));
    }

    @ParameterizedTest
    @ValueSource(strings = {"pageNo=0", "pageSize=-1", "pageSize=0", "pageSize=201", "status=INVALID"})
    void rejectsInvalidRequest(String query) throws Exception {
        mvc.perform(get(USERS + "/page?" + query))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value(400));
    }
}
