package com.motobayi.inventory.application;

import com.motobayi.inventory.api.ConsumedStock;
import com.motobayi.inventory.api.StockReservations;
import com.motobayi.inventory.application.StockEngine.Ref;
import com.motobayi.inventory.application.port.ReservationRepository;
import com.motobayi.inventory.application.port.StockStore.Key;
import com.motobayi.inventory.domain.CostLayer;
import com.motobayi.inventory.domain.MovementType;
import com.motobayi.inventory.domain.Reservation;
import com.motobayi.inventory.domain.StockBalance;
import com.motobayi.shared.domain.Money;
import com.motobayi.shared.domain.NotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
class ReservationService implements StockReservations {

    private final ReservationRepository reservations;
    private final StockEngine engine;

    ReservationService(ReservationRepository reservations, StockEngine engine) {
        this.reservations = reservations;
        this.engine = engine;
    }

    @Override
    @Transactional
    public UUID reserve(UUID warehouseId, UUID partId, int quantity, String referenceType, UUID referenceId) {
        StockBalance balance = engine.lock(List.of(new Key(warehouseId, partId))).values().iterator().next();
        balance.reserve(quantity);
        engine.save(balance);
        Reservation reservation = Reservation.create(warehouseId, partId, quantity, referenceType, referenceId, engine.now());
        reservations.insert(reservation);
        return reservation.id();
    }

    @Override
    @Transactional
    public void release(UUID reservationId) {
        Reservation reservation = load(reservationId);
        reservation.release();
        StockBalance balance = engine.lock(List.of(new Key(reservation.warehouseId(), reservation.partId()))).values().iterator().next();
        balance.releaseReservation(reservation.quantity());
        engine.save(balance);
        reservations.updateStatus(reservation);
    }

    @Override
    @Transactional
    public ConsumedStock consume(UUID reservationId, UUID userId, String referenceNo) {
        Reservation reservation = load(reservationId);
        reservation.consume();
        StockBalance balance = engine.lock(List.of(new Key(reservation.warehouseId(), reservation.partId()))).values().iterator().next();
        List<CostLayer> layers = engine.issue(balance, reservation.quantity(), true, MovementType.WORK_ORDER_ISSUE,
                new Ref(reservation.referenceType(), reservation.referenceId(), referenceNo, userId));
        reservations.updateStatus(reservation);
        return new ConsumedStock(reservationId, reservation.quantity(), CostLayer.total(layers, Money.zero(Money.TRY)));
    }

    private Reservation load(UUID id) {
        return reservations.findByIdForUpdate(id).orElseThrow(() -> new NotFoundException("reservation", id));
    }
}
