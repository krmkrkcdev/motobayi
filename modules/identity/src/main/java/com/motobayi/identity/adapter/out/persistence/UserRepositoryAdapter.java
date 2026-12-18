package com.motobayi.identity.adapter.out.persistence;

import com.motobayi.identity.application.port.UserRepository;
import com.motobayi.identity.domain.AppUser;
import com.motobayi.shared.paging.PageQuery;
import com.motobayi.shared.paging.PageResult;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Repository;

import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Repository
class UserRepositoryAdapter implements UserRepository {

    private final UserJpa jpa;

    UserRepositoryAdapter(UserJpa jpa) {
        this.jpa = jpa;
    }

    @Override
    public Optional<AppUser> findById(UUID id) {
        return jpa.findById(id).map(UserEntity::toDomain);
    }

    /**
     * Dinamik filtre: verilmeyen kriter sorguya hiç eklenmez. ({@code :param is null or ...} kalıbı
     * PostgreSQL'de parametre tipi belirsizliği hatası verebilir ve indeks kullanımını bozar.)
     */
    @Override
    public PageResult<AppUser> search(UUID organizationId, String text, PageQuery page) {
        Specification<UserEntity> spec = Specification.unrestricted();
        if (organizationId != null) {
            spec = spec.and((root, q, cb) -> cb.equal(root.get("organizationId"), organizationId));
        }
        if (text != null && !text.isBlank()) {
            String like = "%" + text.trim().toLowerCase(Locale.forLanguageTag("tr")) + "%";
            spec = spec.and((root, q, cb) -> cb.or(
                    cb.like(cb.lower(root.get("username")), like),
                    cb.like(cb.lower(root.get("fullName")), like)));
        }
        var result = jpa.findAll(spec, PageRequest.of(page.page(), page.size(), Sort.by("fullName")));
        return new PageResult<>(result.getContent().stream().map(UserEntity::toDomain).toList(),
                page.page(), page.size(), result.getTotalElements());
    }

    @Override
    public boolean existsByUsername(String username) {
        return jpa.existsByUsername(username);
    }

    @Override
    public long countByRole(UUID roleId) {
        return jpa.countByRole(roleId);
    }

    @Override
    public void save(AppUser user) {
        UserEntity entity = jpa.findById(user.id()).orElse(null);
        if (entity == null) {
            entity = UserEntity.newFrom(user);
        } else {
            entity.apply(user);
        }
        // Hemen flush: kısıt ihlalleri (ör. aynı kullanıcı adı) burada, telafi kodunun yakalayabileceği
        // yerde ortaya çıksın; transaction commit anına kalmasın.
        jpa.saveAndFlush(entity);
    }
}
