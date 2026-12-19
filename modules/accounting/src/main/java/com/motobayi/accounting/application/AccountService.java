package com.motobayi.accounting.application;

import com.motobayi.accounting.application.port.AccountRepository;
import com.motobayi.accounting.application.port.AccountRepository.Summary;
import com.motobayi.accounting.application.port.LedgerRepository;
import com.motobayi.accounting.application.port.LedgerRepository.StatementLine;
import com.motobayi.accounting.domain.Account;
import com.motobayi.accounting.domain.AccountKind;
import com.motobayi.accounting.domain.AccountingScope;
import com.motobayi.identity.api.OrganizationDirectory;
import com.motobayi.identity.api.OrganizationRef;
import com.motobayi.shared.domain.ConcurrencyConflictException;
import com.motobayi.shared.domain.Money;
import com.motobayi.shared.domain.NotFoundException;
import com.motobayi.shared.domain.OrganizationType;
import com.motobayi.shared.paging.PageQuery;
import com.motobayi.shared.paging.PageResult;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

/** Cari hesaplar ve ekstre. */
@Service
public class AccountService {

    private final AccountRepository accounts;
    private final LedgerRepository ledger;
    private final OrganizationDirectory organizations;
    private final Clock clock;

    public AccountService(AccountRepository accounts, LedgerRepository ledger, OrganizationDirectory organizations, Clock clock) {
        this.accounts = accounts;
        this.ledger = ledger;
        this.organizations = organizations;
        this.clock = clock;
    }

    public record Listed(Summary summary, String ownerName) {
    }

    /** Cari kartı: bilgiler, ekstre (yürüyen bakiyeli hareketler) ve bakiye. */
    public record Detail(Account account, String ownerName, List<StatementLine> statement, Money debit, Money credit, Money balance) {
    }

    @Transactional(readOnly = true)
    public PageResult<Listed> list(AccountingScope scope, AccountKind kind, String text, boolean onlyWithBalance, PageQuery page) {
        PageResult<Summary> result = accounts.search(scope.ownerFilter(), kind, text, onlyWithBalance, page);
        Map<UUID, String> names = names(result.content().stream().map(Summary::ownerId).distinct().toList());
        return result.map(s -> new Listed(s, names.get(s.ownerId())));
    }

    @Transactional(readOnly = true)
    public Detail get(AccountingScope scope, UUID id) {
        Account a = load(id);
        scope.requireCanView(a.ownerId());
        List<StatementLine> lines = ledger.statement(id);
        Money zero = Money.zero(Money.TRY);
        Money debit = lines.stream().map(l -> l.entry().debit()).reduce(zero, Money::plus);
        Money credit = lines.stream().map(l -> l.entry().credit()).reduce(zero, Money::plus);
        return new Detail(a, names(List.of(a.ownerId())).get(a.ownerId()), lines, debit, credit, debit.minus(credit));
    }

    @Transactional
    public Detail create(AccountingScope scope, AccountKind kind, String name, String taxNumber, String phone, String email) {
        scope.requireBook();
        Account a = accounts.save(Account.manual(scope.organizationId(), kind, code(), name, taxNumber, phone, email, clock.instant()));
        return get(scope, a.id());
    }

    @Transactional
    public Detail update(AccountingScope scope, UUID id, long version, String name, String taxNumber, String phone, String email) {
        Account a = load(id);
        scope.requireOwner(a.ownerId());
        if (a.version() != version) {
            throw new ConcurrencyConflictException("Cari hesap", a.code());
        }
        accounts.save(a.update(name, taxNumber, phone, email));
        return get(scope, id);
    }

    /**
     * Organizasyonun defterinde, bir kaynağa (organizasyon ya da iş emri müşterisi) bağlı cari: yoksa açılır, adı
     * değişmişse güncellenir. Olaylar ve ayna faturalar bunu kullanır.
     */
    @Transactional
    public Account ensureLinked(UUID ownerId, AccountKind kind, UUID refId, String name, String taxNumber, String phone, String email) {
        return accounts.findLinked(ownerId, kind, refId)
                .map(existing -> {
                    Account synced = existing.syncFromSource(name, taxNumber);
                    return synced.sameAs(existing) ? existing : accounts.save(synced);
                })
                // Aynı anda iki olay aynı cariyi açmaya çalışırsa tekil indeks birini durdurur; o transaction geri alınır,
                // mesaj yeniden denenir ve ikinci denemede açılmış cariyi bulur.
                .orElseGet(() -> accounts.save(Account.linked(ownerId, kind, refId, code(), name, taxNumber, phone, email, clock.instant())));
    }

    /** Platformdaki bir organizasyonun, başka bir organizasyonun defterindeki carisi. */
    @Transactional
    public Account ensureOrganization(UUID ownerId, UUID organizationId) {
        OrganizationRef org = organizations.findAll(List.of(organizationId)).stream().findFirst()
                .orElseThrow(() -> new NotFoundException("Organizasyon", organizationId));
        AccountKind kind = org.type() == OrganizationType.DISTRIBUTOR ? AccountKind.DISTRIBUTOR : AccountKind.DEALER;
        return ensureLinked(ownerId, kind, organizationId, org.name(), org.taxNumber(), null, null);
    }

    Account load(UUID id) {
        return accounts.findById(id).orElseThrow(() -> new NotFoundException("Cari hesap", id));
    }

    Map<UUID, String> names(Collection<UUID> ids) {
        return organizations.findAll(ids).stream().collect(Collectors.toMap(OrganizationRef::id, OrganizationRef::name));
    }

    private String code() {
        return "CR-%06d".formatted(accounts.nextCode());
    }
}
