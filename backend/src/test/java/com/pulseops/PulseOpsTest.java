package com.pulseops;

import com.pulseops.entity.Role;
import com.pulseops.entity.User;
import com.pulseops.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties="monitor.enabled=false")
@AutoConfigureMockMvc
@Transactional
class PulseOpsTest {
    @Autowired UserRepository users;
    @Autowired MockMvc api;

    @Test
    void bothDependenciesRespond() throws Exception {
        api.perform(get("/api/health"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.postgres").value(true))
            .andExpect(jsonPath("$.redis").value(true));
    }

    @Test
    void newUserIsAViewerAndCanBeFoundByLowercaseEmail() {
        User user = users.saveAndFlush(new User("Demo", " Demo@Example.test ", "test-hash"));
        assertNotNull(user.getId());
        User found = users.findByEmail("demo@example.test").orElseThrow();
        assertEquals(Role.VIEWER, found.getRole());
        assertEquals(user.getId(), found.getId());
    }

    @Test
    void databaseRejectsDuplicateEmail() {
        users.saveAndFlush(new User("First", "one@example.test", "test-hash"));
        User duplicate = new User("Second", "ONE@example.test", "test-hash");
        assertThrows(DataIntegrityViolationException.class, () -> users.saveAndFlush(duplicate));
    }
}
