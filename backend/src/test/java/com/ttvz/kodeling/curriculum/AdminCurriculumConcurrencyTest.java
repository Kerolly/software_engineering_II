package com.ttvz.kodeling.curriculum;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

@SpringBootTest(properties = "FIREBASE_PROJECT_ID=demo-kodeling")
class AdminCurriculumConcurrencyTest {
    private final String subject = UUID.randomUUID().toString();
    private final JdbcTemplate db;
    private final MockMvc mvc;
    private UUID language;
    private String group;

    @Autowired
    AdminCurriculumConcurrencyTest(JdbcTemplate db, WebApplicationContext context) {
        this.db = db;
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
    }

    @BeforeEach
    void createCommittedFixtures() {
        db.update("INSERT INTO users (auth_subject, email, display_name, role) VALUES (?, 'a@test', 'Admin', 'ADMIN')",
            subject);
        language = db.queryForObject("""
            INSERT INTO languages (code, name, position)
            SELECT ?, 'Concurrency test', coalesce(max(position), 0) + 1 FROM languages RETURNING id
            """, UUID.class, subject);
        group = "/api/v1/admin/languages/" + language + "/stages";
    }

    @AfterEach
    void removeFixtures() {
        db.update("DELETE FROM stages WHERE language_id = ?", language);
        db.update("DELETE FROM languages WHERE id = ?", language);
        db.update("DELETE FROM users WHERE auth_subject = ?", subject);
    }

    @Test
    void concurrentCreatesAndReorderUseTheCommittedMembership() throws Exception {
        assertThat(race(() -> create("First"), () -> create("Second"))).containsExactly(201, 201);
        var original = db.queryForList("SELECT id FROM stages WHERE language_id = ? ORDER BY position",
            UUID.class, language);
        String reversed = "{\"orderedIds\":[\"" + original.get(1) + "\",\"" + original.get(0) + "\"]}";
        List<Integer> statuses = race(() -> call(put(group + "/order"), reversed), () -> create("Third"));
        assertThat(statuses.get(0)).isIn(204, 409);
        assertThat(statuses.get(1)).isEqualTo(201);
        assertThat(db.queryForList("SELECT position FROM stages WHERE language_id = ? ORDER BY position",
            Integer.class, language)).containsExactly(1, 2, 3);
        var expected = statuses.get(0) == 204 ? original.reversed() : original;
        assertThat(db.queryForList("SELECT id FROM stages WHERE language_id = ? AND position < 3 ORDER BY position",
            UUID.class, language)).isEqualTo(expected);
        assertThat(db.queryForObject("SELECT name FROM stages WHERE language_id = ? AND position = 3",
            String.class, language)).isEqualTo("Third");
        assertThat(call(put(group + "/order"), reversed)).isEqualTo(409);
        assertThat(db.queryForList("SELECT id FROM stages WHERE language_id = ? AND position < 3 ORDER BY position",
            UUID.class, language)).isEqualTo(expected);
    }

    @Test
    void archiveRetryKeepsOriginalTimestampAcrossTransactions() throws Exception {
        String url = "/api/v1/admin/languages/" + language;
        assertThat(call(delete(url), "")).isEqualTo(204);
        OffsetDateTime archivedAt = archiveTime();
        assertThat(archivedAt).isNotNull();
        assertThat(call(delete(url), "")).isEqualTo(204);
        assertThat(archiveTime()).isEqualTo(archivedAt);
    }

    private OffsetDateTime archiveTime() {
        return db.queryForObject("SELECT archived_at FROM languages WHERE id = ?", OffsetDateTime.class, language);
    }

    private int create(String name) throws Exception {
        return call(post(group), "{\"name\":\"" + name + "\"}");
    }

    private int call(MockHttpServletRequestBuilder request, String body) throws Exception {
        return mvc.perform(request.with(jwt().jwt(token -> token.subject(subject).claim("email", "a@test")))
            .contentType(MediaType.APPLICATION_JSON).content(body)).andReturn().getResponse().getStatus();
    }

    private List<Integer> race(Callable<Integer> first, Callable<Integer> second) throws Exception {
        var barrier = new CyclicBarrier(2);
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            var a = pool.submit(() -> {
                barrier.await(10, TimeUnit.SECONDS);
                return first.call();
            });
            var b = pool.submit(() -> {
                barrier.await(10, TimeUnit.SECONDS);
                return second.call();
            });
            return List.of(a.get(20, TimeUnit.SECONDS), b.get(20, TimeUnit.SECONDS));
        }
    }
}
