package com.jankominek.disenchantment.e2e;

import io.github.h7kz.proofstone.api.Agent;
import io.github.h7kz.proofstone.api.PluginHandle;
import java.util.List;

/**
 * Declares Disenchantment log records a test expects, such as the documented warning for a rejected config value.
 * The hooks plugin drops them before the harness log guard sees them and counts each pattern, so the test asserts the
 * warning was logged ({@link #count}) instead of hiding it. Open it before the {@link Cfg} that triggers the warning,
 * in the same try-with-resources, so it closes after the config is reverted. Needs the hooks jar in {@code @Proofstone}.
 */
final class ExpectedLog implements AutoCloseable {

    private final PluginHandle hooks;

    private ExpectedLog(Agent agent, List<String> patterns) {
        this.hooks = agent.plugin("DisenchantmentE2eHooks");
        for (int i = 0; i < patterns.size(); i++) {
            hooks.patchConfig("observed.expectedLog.p" + i, 0);
        }
        hooks.patchConfig("expectLog", patterns);
    }

    static ExpectedLog of(Agent agent, String... patterns) {
        return new ExpectedLog(agent, List.of(patterns));
    }

    /** How many records matched the pattern with this index so far. */
    int count(int index) {
        Object value = hooks.config("observed.expectedLog.p" + index);
        return value instanceof Number number ? number.intValue() : 0;
    }

    @Override
    public void close() {
        hooks.patchConfig("expectLog", List.of());
    }
}
