package com.motobayi.inventory.application.port;

import com.motobayi.inventory.domain.Reservation;

import java.util.Optional;
import java.util.UUID;

public interface ReservationRepository {

    void insert(Reservation reservation);

    void updateStatus(Reservation reservation);

    Optional<Reservation> findByIdForUpdate(UUID id);
}
