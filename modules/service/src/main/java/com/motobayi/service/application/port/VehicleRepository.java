package com.motobayi.service.application.port;

import com.motobayi.service.domain.Vehicle;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface VehicleRepository {

    Optional<Vehicle> findById(UUID id);

    List<Vehicle> findAllById(Collection<UUID> ids);

    Optional<Vehicle> findByVin(String vin);

    /** Ekler ya da günceller; sürüm tutmazsa {@code ConcurrencyConflictException}. */
    Vehicle save(Vehicle vehicle);
}
