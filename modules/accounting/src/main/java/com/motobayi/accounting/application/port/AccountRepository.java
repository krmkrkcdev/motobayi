package com.motobayi.accounting.application.port;

import com.motobayi.accounting.domain.Account;
import com.motobayi.accounting.domain.AccountKind;
import com.motobayi.shared.domain.Money;
import com.motobayi.shared.paging.PageQuery;
import com.motobayi.shared.paging.PageResult;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AccountRepository {

    Optional<Account> findById(UUID id);

    Optional<Account> findLinked(UUID ownerId, AccountKind kind, UUID refId);

    /** Defterde platformdaki organizasyonlara (bayi, distribütör) bağlı cariler. */
    List<Account> organizationAccounts(UUID ownerId);

    Account save(Account account);

    long nextCode();

    /** @param ownerIdOrNull null: tüm organizasyonlar (platform) */
    PageResult<Summary> search(UUID ownerIdOrNull, AccountKind kindOrNull, String text, boolean onlyWithBalance, PageQuery page);

    /**
     * @param linked  bir organizasyona ya da iş emri müşterisine bağlı
     * @param balance borç − alacak; artı: karşı taraf bize borçlu
     * @param overdue vadesi geçmiş açık fatura tutarı (alacak faturaları artı, borç faturaları eksi)
     */
    record Summary(UUID id, UUID ownerId, AccountKind kind, boolean linked, String code, String name, String taxNumber, Money debit, Money credit,
                   Money balance, Money overdue) {
    }
}
