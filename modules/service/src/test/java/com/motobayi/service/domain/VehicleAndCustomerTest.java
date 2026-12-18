package com.motobayi.service.domain;

import com.motobayi.shared.domain.DomainException;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class VehicleAndCustomerTest {

    static final LocalDate TODAY = LocalDate.of(2026, 12, 19);

    Vehicle vehicle(String vin, String plate) {
        return Vehicle.register(vin, UUID.randomUUID(), UUID.randomUUID(), plate, LocalDate.of(2025, 1, 1), 1_000, UUID.randomUUID(), TODAY);
    }

    @Test
    void vinAndPlateAreNormalized() {
        Vehicle v = vehicle(" nmbk125n0ra000001 ", "34 abc 123");
        assertThat(v.vin()).isEqualTo("NMBK125N0RA000001");
        assertThat(v.plate()).isEqualTo("34ABC123");
        assertThat(vehicle("NMBK125N0RA000002", " ").plate()).isNull();
    }

    @Test
    void rejectsInvalidVinAndPlate() {
        // O harfi VIN'de kullanılmaz (0 ile karışır).
        assertThatThrownBy(() -> vehicle("NMBK125NORA000001", null)).extracting("code").isEqualTo("vehicle.invalid-vin");
        assertThatThrownBy(() -> vehicle("NMBK125N0RA00001", null)).extracting("code").isEqualTo("vehicle.invalid-vin");
        assertThatThrownBy(() -> vehicle("NMBK125N0RA000001", "99ABC123")).extracting("code").isEqualTo("vehicle.invalid-plate");
    }

    @Test
    void kmCannotGoBackwards() {
        Vehicle v = vehicle("NMBK125N0RA000001", null).recordKm(5_000);
        assertThat(v.lastKm()).isEqualTo(5_000);
        assertThatThrownBy(() -> v.recordKm(4_999)).isInstanceOf(DomainException.class).extracting("code").isEqualTo("vehicle.km-decreased");
    }

    @Test
    void warrantyStartCannotBeInFuture() {
        assertThatThrownBy(() -> Vehicle.register("NMBK125N0RA000001", UUID.randomUUID(), UUID.randomUUID(), null,
                TODAY.plusDays(1), 0, UUID.randomUUID(), TODAY)).extracting("code").isEqualTo("vehicle.invalid-warranty-start");
    }

    @Test
    void phoneIsNormalizedToElevenDigits() {
        assertThat(Customer.normalizePhone("+90 (532) 000 11 22")).isEqualTo("05320001122");
        assertThat(Customer.normalizePhone("532 000 11 22")).isEqualTo("05320001122");
        assertThatThrownBy(() -> Customer.normalizePhone("12345")).extracting("code").isEqualTo("customer.invalid-phone");
    }
}
