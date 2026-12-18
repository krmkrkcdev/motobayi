package com.motobayi.identity.adapter.out.persistence;

import com.motobayi.identity.application.port.PageRepository;
import com.motobayi.identity.domain.Page;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
class PageRepositoryAdapter implements PageRepository {

    private final PageJpa jpa;

    PageRepositoryAdapter(PageJpa jpa) {
        this.jpa = jpa;
    }

    @Override
    public List<Page> findAll() {
        return jpa.findAllByOrderBySortOrderAsc().stream().map(PageEntity::toDomain).toList();
    }
}
