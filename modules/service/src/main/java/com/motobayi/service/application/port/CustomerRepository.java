package com.motobayi.service.application.port;

import com.motobayi.service.domain.Customer;
import com.motobayi.shared.paging.PageQuery;
import com.motobayi.shared.paging.PageResult;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CustomerRepository {

    Optional<Customer> findById(UUID id);

    List<Customer> findAllById(Collection<UUID> ids);

    /** Ad ya da telefonda geçen metin (telefon için rakamlar karşılaştırılır). */
    PageResult<Customer> search(UUID dealerId, String textOrNull, PageQuery page);

    Customer save(Customer customer);
}
