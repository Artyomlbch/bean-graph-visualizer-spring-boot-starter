package org.artyomlbch.beangraphvisualizer.exporter;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class FingerprintTest {

    @Test
    void generatedIndexesAreDropped() {
        String json = "{\"from\": \"ownerRepository\", \"to\": \"jpa.named-queries#2\"}";
        assertThat(DatasetExporter.withoutGeneratedIndexes(json))
                .isEqualTo("{\"from\": \"ownerRepository\", \"to\": \"jpa.named-queries#\"}");
    }

    // номер не в конце имени и обычные числа не трогаются
    @Test
    void otherNumbersStay() {
        String json = "{\"id\": \"cache#1x\", \"count\": 42, \"name\": \"v2\"}";
        assertThat(DatasetExporter.withoutGeneratedIndexes(json)).isEqualTo(json);
    }
}
