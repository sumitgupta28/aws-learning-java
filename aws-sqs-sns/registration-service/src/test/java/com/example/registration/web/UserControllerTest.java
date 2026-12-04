package com.example.registration.web;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.example.registration.user.EmailAlreadyRegisteredException;
import com.example.registration.user.RegisterUserResponse;
import com.example.registration.user.UserService;
import com.example.registration.user.UserStatus;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import software.amazon.awssdk.services.sqs.model.SqsException;

@WebMvcTest(UserController.class)
class UserControllerTest {

    private static final String VALID = """
            {"fullName":"Ada Lovelace","email":"ada@example.com","password":"s3cretPass"}""";

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserService userService;

    @Test
    void returns201WithUserIdAndStatus() throws Exception {
        UUID id = UUID.randomUUID();
        when(userService.register(any()))
                .thenReturn(new RegisterUserResponse(id, "ada@example.com", UserStatus.PENDING_VERIFICATION));

        mockMvc.perform(post("/api/v1/users/register").contentType(MediaType.APPLICATION_JSON).content(VALID))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.userId").value(id.toString()))
                .andExpect(jsonPath("$.status").value("PENDING_VERIFICATION"));
    }

    @Test
    void returns400WithFieldErrorsForInvalidPayload() throws Exception {
        mockMvc.perform(post("/api/v1/users/register").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"","email":"not-an-email","password":"short"}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.fullName").exists())
                .andExpect(jsonPath("$.errors.email").exists())
                .andExpect(jsonPath("$.errors.password").exists());

        verifyNoInteractions(userService);
    }

    @Test
    void returns409ForDuplicateEmail() throws Exception {
        when(userService.register(any())).thenThrow(new EmailAlreadyRegisteredException("ada@example.com"));

        mockMvc.perform(post("/api/v1/users/register").contentType(MediaType.APPLICATION_JSON).content(VALID))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.title").value("Email already registered"));
    }

    @Test
    void returns502WhenSqsFails() throws Exception {
        when(userService.register(any())).thenThrow(SqsException.builder().message("down").build());

        mockMvc.perform(post("/api/v1/users/register").contentType(MediaType.APPLICATION_JSON).content(VALID))
                .andExpect(status().isBadGateway());
    }
}
