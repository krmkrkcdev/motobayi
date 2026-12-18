package com.motobayi.inventory.application.port;

import com.motobayi.inventory.domain.Transfer;
import com.motobayi.shared.paging.PageQuery;
import com.motobayi.shared.paging.PageResult;

import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

public interface TransferRepository {

    long nextNumber();

    void insert(Transfer transfer);

    /** Durum değişikliği; sürüm tutmazsa {@code ConcurrencyConflictException}. */
    void updateStatus(Transfer transfer);

    Optional<Transfer> findById(UUID id);

    /** Satırı kilitleyerek okur: aynı transferi iki kişi aynı anda teslim alamaz. */
    Optional<Transfer> findByIdForUpdate(UUID id);

    /** {@code organizationIdsOrNull == null}: hepsi; aksi halde gönderen ya da alıcısı bu organizasyonlar olanlar. */
    PageResult<Transfer> page(Collection<UUID> organizationIdsOrNull, PageQuery page);
}
