package com.fieldsync.spike;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Throwaway spike: confirms the build compiles with --release 25 and that the language
 * features we plan to use in the sync result model (records, sealed types, pattern switch) work.
 */
class Java25LanguageSpikeTest {

    sealed interface Outcome permits Applied, Merged, Conflict {
    }

    record Applied(long version) implements Outcome {
    }

    record Merged(long version) implements Outcome {
    }

    record Conflict(String field) implements Outcome {
    }

    static String describe(Outcome outcome) {
        return switch (outcome) {
            case Applied applied -> "applied@" + applied.version();
            case Merged merged -> "merged@" + merged.version();
            case Conflict conflict -> "conflict:" + conflict.field();
        };
    }

    @Test
    void sealedRecordsAndExhaustivePatternSwitch() {
        assertThat(describe(new Applied(1))).isEqualTo("applied@1");
        assertThat(describe(new Merged(5))).isEqualTo("merged@5");
        assertThat(describe(new Conflict("description"))).isEqualTo("conflict:description");
    }
}
