package com.example.shelter;

import com.example.shelter.model.SessionStatus;
import com.example.shelter.repository.UserSessionRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:jwtlab;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "server.ssl.enabled=false",
        "server.ssl.key-store-password=unused",
        "ADMIN_INITIAL_PASSWORD=AdminTest9!",
        // Ключ для тестов.
        "jwt.secret=AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8="
})
@AutoConfigureMockMvc
class JwtFlowTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired UserSessionRepository sessions;

    @Test
    void loginRefreshAndReuse() throws Exception {
        String login = mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"admin\",\"password\":\"AdminTest9!\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        JsonNode old = json.readTree(login);
        String oldAccess = old.get("accessToken").asText();
        String oldRefresh = old.get("refreshToken").asText();

        mvc.perform(get("/api/animals").header("Authorization", "Bearer " + oldAccess))
                .andExpect(status().isOk());
        mvc.perform(get("/api/animals").header("Authorization", "Bearer " + oldRefresh))
                .andExpect(status().isUnauthorized());

        var changed = mvc.perform(post("/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"" + oldRefresh + "\"}"))
                .andExpect(status().isOk()).andReturn();
        JsonNode next = json.readTree(changed.getResponse().getContentAsString());
        assertNotEquals(oldAccess, next.get("accessToken").asText());
        assertNotEquals(oldRefresh, next.get("refreshToken").asText());

        assertEquals(SessionStatus.USED, sessions.findAll().stream()
                .filter(s -> s.getRefreshToken().equals(oldRefresh)).findFirst().orElseThrow().getStatus());
        mvc.perform(post("/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"" + oldRefresh + "\"}"))
                .andExpect(status().isUnauthorized());
        assertEquals(SessionStatus.REVOKED, sessions.findAll().stream()
                .filter(s -> s.getRefreshToken().equals(oldRefresh)).findFirst().orElseThrow().getStatus());
        assertEquals(SessionStatus.ACTIVE, sessions.findAll().stream()
                .filter(s -> s.getRefreshToken().equals(next.get("refreshToken").asText()))
                .findFirst().orElseThrow().getStatus());
        mvc.perform(get("/api/animals").header("Authorization", "Bearer " + next.get("accessToken").asText()))
                .andExpect(status().isOk());
    }

    @Test
    void registrationAndInputErrors() throws Exception {
        mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"admin\",\"password\":\"wrong\"}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"admin\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/auth/refresh").contentType(MediaType.APPLICATION_JSON)
                .content("{\"refreshToken\":\"bad.token\"}"))
                .andExpect(status().isUnauthorized());
        String request = "{\"name\":\"Тест\",\"username\":\"jwt_test_1\",\"password\":\"StudyPass123!\"}";
        mvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isCreated());
        mvc.perform(post("/auth/register").contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isConflict());
    }
}
