package com.motobayi.catalog.domain;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

class VehicleModelTest {

    @Test
    void electricModelHasNoEngineDisplacement() {
        VehicleModel.create(UUID.randomUUID(), "VE3", "V-E3", VehicleCategory.ELECTRIC, null);
        assertThatThrownBy(() -> VehicleModel.create(UUID.randomUUID(), "VE3", "V-E3", VehicleCategory.ELECTRIC, 125))
                .extracting("code").isEqualTo("model.electric-has-no-cc");
    }

    @Test
    void combustionModelNeedsRealisticDisplacement() {
        assertThatThrownBy(() -> VehicleModel.create(UUID.randomUUID(), "K1", "K1", VehicleCategory.NAKED, 10))
                .extracting("code").isEqualTo("model.invalid-cc");
    }
}
