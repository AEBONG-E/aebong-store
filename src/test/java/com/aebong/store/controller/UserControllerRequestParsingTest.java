package com.aebong.store.controller;

import com.aebong.store.config.JacksonConfig;
import com.aebong.store.controller.user.api.UserController;
import com.aebong.store.service.user.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.BDDMockito.then;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Request body parsing errors must be answered with 400, not 500 (#65).
 * JacksonConfig is imported so that the same ObjectMapper as production
 * (unknown properties are rejected) is used.
 */
@Import(JacksonConfig.class)
@WebMvcTest(UserController.class)
class UserControllerRequestParsingTest {

    @Autowired private MockMvc mockMvc;
    @MockBean private UserService userService;

    @Test
    void 사용자수정_실패_허용되지_않은_telNumber_필드_포함시_400() throws Exception {

        String body = """
                {"userPassword":"pw-test-2","firstName":"gil","lastName":"hong","gender":"MALE",
                 "mobileNumber":"01091001012","nickName":"nick65","telNumber":"0212345678",
                 "address1":"test-addr","zipcode":"00000"}
                """;

        mockMvc.perform(patch("/api/v1/users/{userAccount}", "qa65@example.test")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"))
                .andExpect(jsonPath("$.message").value("잘못된 요청입니다."))
                .andExpect(jsonPath("$.data").doesNotExist());

        then(userService).shouldHaveNoInteractions();
    }

    @Test
    void 사용자수정_실패_JSON_형식_오류시_400() throws Exception {

        mockMvc.perform(patch("/api/v1/users/{userAccount}", "qa65@example.test")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"userPassword\":"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("BAD_REQUEST"));

        then(userService).shouldHaveNoInteractions();
    }

}
