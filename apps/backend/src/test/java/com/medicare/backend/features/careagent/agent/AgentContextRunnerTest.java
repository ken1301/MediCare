package com.medicare.backend.features.careagent.agent;

import static org.assertj.core.api.Assertions.assertThat;

import com.medicare.backend.features.family.context.FamilyRequestContext;
import com.medicare.backend.features.family.enums.FamilyRole;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

class AgentContextRunnerTest {

    private final ExecutorService pool = Executors.newSingleThreadExecutor();
    private final AgentContextRunner runner = new AgentContextRunner(pool);

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        FamilyRequestContext.clear();
        pool.shutdownNow();
    }

    @Test
    void twoUsersInterleavedNeverSeeEachOther() throws Exception {
        // By turn, not in order: a worker replaced after a failure may run a new turn before queued ones.
        Map<Integer, String> seen = new ConcurrentHashMap<>();
        for (int turn = 0; turn < 20; turn++) {
            boolean first = turn % 2 == 0;
            boolean fails = turn % 5 == 0;
            int number = turn;
            request(first ? "an@example.test" : "binh@example.test", first ? 1L : 2L,
                    first ? FamilyRole.OWNER : FamilyRole.MEMBER);
            runner.submit(() -> {
                seen.put(number, describe());
                if (fails) {
                    throw new IllegalStateException("turn failed");
                }
            });
            // The request thread moves on to somebody else while the turn may still be waiting.
            SecurityContextHolder.getContext().setAuthentication(null);
            SecurityContextHolder.clearContext();
            FamilyRequestContext.clear();
        }
        finish();

        assertThat(seen).hasSize(20);
        for (int turn = 0; turn < 20; turn++) {
            assertThat(seen.get(turn)).isEqualTo(turn % 2 == 0
                    ? "an@example.test 1 OWNER" : "binh@example.test 2 MEMBER");
        }
    }

    @Test
    void contextIsClearedAfterAFailedRun() throws Exception {
        List<String> seen = new CopyOnWriteArrayList<>();
        request("an@example.test", 1L, FamilyRole.OWNER);
        runner.submit(() -> {
            throw new IllegalStateException("turn failed");
        });
        pool.submit(() -> seen.add(describe()));
        finish();

        assertThat(seen).containsExactly("nobody null null");
    }

    private void finish() throws InterruptedException {
        pool.shutdown();
        assertThat(pool.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
    }

    private static void request(String name, Long familyId, FamilyRole role) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(name, null, List.of()));
        FamilyRequestContext.set(familyId, role);
    }

    private static String describe() {
        var authentication = SecurityContextHolder.getContext().getAuthentication();
        return (authentication == null ? "nobody" : authentication.getName())
                + " " + FamilyRequestContext.getFamilyId() + " " + FamilyRequestContext.getRole();
    }
}
