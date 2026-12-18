package com.motobayi.inventory.adapter.out.persistence;

import com.motobayi.inventory.application.port.ReservationRepository;
import com.motobayi.inventory.domain.Reservation;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

import static com.motobayi.inventory.adapter.out.persistence.Rows.instant;
import static com.motobayi.inventory.adapter.out.persistence.Rows.ts;
import static com.motobayi.inventory.adapter.out.persistence.Rows.uuid;

@Repository
class JdbcReservationRepository implements ReservationRepository {

    private final JdbcClient jdbc;

    JdbcReservationRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void insert(Reservation r) {
        jdbc.sql("""
                        insert into stock_reservation (id, warehouse_id, part_id, quantity, reference_type, reference_id, status, created_at)
                        values (?, ?, ?, ?, ?, ?, ?, ?)""")
                .params(r.id(), r.warehouseId(), r.partId(), r.quantity(), r.referenceType(), r.referenceId(),
                        r.status().name(), ts(r.createdAt()))
                .update();
    }

    @Override
    public void updateStatus(Reservation r) {
        jdbc.sql("update stock_reservation set status = ? where id = ?").params(r.status().name(), r.id()).update();
    }

    @Override
    public Optional<Reservation> findByIdForUpdate(UUID id) {
        return jdbc.sql("select * from stock_reservation where id = ? for update").param(id)
                .query((rs, n) -> new Reservation(uuid(rs, "id"), uuid(rs, "warehouse_id"), uuid(rs, "part_id"),
                        rs.getInt("quantity"), rs.getString("reference_type"), uuid(rs, "reference_id"),
                        Reservation.Status.valueOf(rs.getString("status")), instant(rs, "created_at")))
                .optional();
    }
}
