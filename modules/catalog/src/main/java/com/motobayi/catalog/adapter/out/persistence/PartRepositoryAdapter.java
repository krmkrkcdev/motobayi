package com.motobayi.catalog.adapter.out.persistence;

import com.motobayi.catalog.application.port.PartRepository;
import com.motobayi.catalog.domain.Part;
import com.motobayi.catalog.domain.PartGroup;
import com.motobayi.shared.domain.ConcurrencyConflictException;
import com.motobayi.shared.paging.PageQuery;
import com.motobayi.shared.paging.PageResult;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Repository;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

@Repository
class PartRepositoryAdapter implements PartRepository {

    private static final Locale TURKISH = Locale.forLanguageTag("tr-TR");

    private final PartJpa parts;
    private final PartGroupJpa groups;

    PartRepositoryAdapter(PartJpa parts, PartGroupJpa groups) {
        this.parts = parts;
        this.groups = groups;
    }

    @Override
    public PageResult<Part> search(PartSearch c, PageQuery page) {
        if (c.distributorIdsOrNull() != null && c.distributorIdsOrNull().isEmpty()) {
            return new PageResult<>(List.of(), page.page(), page.size(), 0);
        }
        var result = parts.findAll(specification(c), PageRequest.of(page.page(), page.size(), Sort.by("code")));
        return new PageResult<>(result.getContent().stream().map(PartEntity::toDomain).toList(),
                page.page(), page.size(), result.getTotalElements());
    }

    /**
     * Dinamik WHERE koşulu. Metin araması büyük/küçük harf duyarsızdır:
     * <ul>
     *   <li>Ad sütunu Türkçe ICU sıralamasıyla tanımlı; PostgreSQL {@code lower('IŞIK')} = 'ışık' üretir.
     *       Aranan metni Java'da da Türkçe kurallarla küçültüyoruz ki iki taraf aynı sonucu versin.</li>
     *   <li>Kodlar ASCII; onları dil bağımsız (ROOT) küçültüyoruz, yoksa Türkçe kuralla "I" → "ı" olur ve eşleşmez.</li>
     *   <li>{@code %} ve {@code _} LIKE'ta joker karakterdir; kullanıcı metnindekileri kaçış karakteriyle etkisizleştiriyoruz.</li>
     * </ul>
     */
    private static Specification<PartEntity> specification(PartSearch c) {
        return (root, query, cb) -> {
            List<Predicate> where = new ArrayList<>();
            if (c.distributorIdsOrNull() != null) {
                where.add(root.get("distributorId").in(c.distributorIdsOrNull()));
            }
            if (c.text() != null) {
                where.add(cb.or(
                        cb.like(cb.lower(root.get("name")), contains(c.text().toLowerCase(TURKISH)), '\\'),
                        cb.like(cb.lower(root.get("code")), contains(c.text().toLowerCase(Locale.ROOT)), '\\')));
            }
            if (c.groupId() != null) {
                where.add(cb.equal(root.get("partGroupId"), c.groupId()));
            }
            if (c.active() != null) {
                where.add(cb.equal(root.get("active"), c.active()));
            }
            if (c.modelId() != null) {
                where.add(cb.or(cb.isTrue(root.get("universal")),
                        cb.isMember(c.modelId(), root.<Collection<UUID>>get("fitModelIds"))));
            }
            return cb.and(where.toArray(Predicate[]::new));
        };
    }

    private static String contains(String text) {
        return "%" + text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
    }

    @Override
    public Optional<Part> findById(UUID id) {
        return parts.findById(id).map(PartEntity::toDomain);
    }

    @Override
    public List<Part> findAllById(Collection<UUID> ids) {
        return ids.isEmpty() ? List.of() : parts.findAllById(ids).stream().map(PartEntity::toDomain).toList();
    }

    @Override
    public boolean codeExists(UUID distributorId, String code) {
        return parts.existsByDistributorIdAndCode(distributorId, code);
    }

    @Override
    public void save(Part part) {
        PartEntity entity = parts.findById(part.id()).orElse(null);
        if (entity == null) {
            entity = PartEntity.newFrom(part);
        } else {
            if (entity.version() != part.version()) {
                throw new ConcurrencyConflictException("Parça", part.code());
            }
            entity.apply(part);
        }
        parts.saveAndFlush(entity);
    }

    @Override
    public List<PartGroup> findGroups(Set<UUID> distributorIdsOrNull) {
        if (distributorIdsOrNull != null && distributorIdsOrNull.isEmpty()) {
            return List.of();
        }
        var entities = distributorIdsOrNull == null ? groups.findAllByOrderByName()
                : groups.findByDistributorIdInOrderByName(distributorIdsOrNull);
        return entities.stream().map(PartGroupEntity::toDomain).toList();
    }

    @Override
    public List<PartGroup> findGroupsById(Collection<UUID> ids) {
        return ids.isEmpty() ? List.of() : groups.findAllById(ids).stream().map(PartGroupEntity::toDomain).toList();
    }

    @Override
    public Optional<PartGroup> findGroup(UUID id) {
        return groups.findById(id).map(PartGroupEntity::toDomain);
    }

    @Override
    public boolean groupCodeExists(UUID distributorId, String code) {
        return groups.existsByDistributorIdAndCode(distributorId, code);
    }

    @Override
    public void save(PartGroup group) {
        groups.saveAndFlush(PartGroupEntity.from(group));
    }
}
