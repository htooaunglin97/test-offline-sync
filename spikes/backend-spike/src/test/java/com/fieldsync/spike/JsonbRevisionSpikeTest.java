package com.fieldsync.spike;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
class JsonbRevisionSpikeTest {

    @Autowired
    SpikeRecordRepository records;

    @Autowired
    SpikeRevisionRepository revisions;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void flywayJpaValidateAndJsonbRevisionRoundTrip() {
        UUID recordId = UUID.randomUUID();
        records.saveAndFlush(new SpikeRecord(recordId, "Check pump pressure"));

        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("title", "Check pump pressure");
        snapshot.put("status", "IN_PROGRESS");
        snapshot.put("priority", "HIGH");
        snapshot.put("assigneeId", null);
        snapshot.put("tags", List.of("field", "urgent"));
        snapshot.put("nested", Map.of("pressureBar", 4.2, "safe", true));

        UUID revisionId = UUID.randomUUID();
        revisions.saveAndFlush(new SpikeRevision(revisionId, recordId, 1, snapshot));

        // 1) Flyway migration ran and the column is real PostgreSQL jsonb.
        assertThat(jdbc.queryForObject(
                "select count(*) from flyway_schema_history where success = true", Integer.class))
                .isGreaterThanOrEqualTo(1);
        assertThat(jdbc.queryForObject("""
                select data_type from information_schema.columns
                where table_name = 'spike_revisions' and column_name = 'data'
                """, String.class)).isEqualTo("jsonb");
        assertThat(jdbc.queryForObject(
                "select data->>'status' from spike_revisions where id = ?", String.class, revisionId))
                .isEqualTo("IN_PROGRESS");
        assertThat(jdbc.queryForObject(
                "select data->'tags'->>1 from spike_revisions where id = ?", String.class, revisionId))
                .isEqualTo("urgent");
        assertThat(jdbc.queryForObject(
                "select data->'nested'->>'pressureBar' from spike_revisions where id = ?", String.class, revisionId))
                .isEqualTo("4.2");

        // 2) The snapshot round-trips through Hibernate's JSON mapping back into Java collections.
        SpikeRevision loaded = revisions.findById(revisionId).orElseThrow();
        assertThat(loaded.getData())
                .containsEntry("title", "Check pump pressure")
                .containsEntry("status", "IN_PROGRESS");
        @SuppressWarnings("unchecked")
        List<Object> tags = (List<Object>) loaded.getData().get("tags");
        assertThat(tags).containsExactly("field", "urgent");
        @SuppressWarnings("unchecked")
        Map<String, Object> nested = (Map<String, Object>) loaded.getData().get("nested");
        assertThat(nested).containsEntry("safe", true);

        // 3) Hibernate @Version increments on update, and JPA validated the mappings at startup.
        SpikeRecord record = records.findById(recordId).orElseThrow();
        assertThat(record.getVersion()).isZero();
        record.rename("Check pump pressure (reissued)");
        records.saveAndFlush(record);
        assertThat(records.findById(recordId).orElseThrow().getVersion()).isEqualTo(1);
    }
}
