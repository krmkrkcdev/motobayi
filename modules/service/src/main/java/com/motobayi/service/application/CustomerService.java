package com.motobayi.service.application;

import com.motobayi.service.application.port.CustomerRepository;
import com.motobayi.service.domain.Customer;
import com.motobayi.service.domain.ServiceScope;
import com.motobayi.shared.domain.ConcurrencyConflictException;
import com.motobayi.shared.domain.NotFoundException;
import com.motobayi.shared.paging.PageQuery;
import com.motobayi.shared.paging.PageResult;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/** Müşteriler bayiye aittir; yalnızca bayi kullanıcıları görür ve yönetir. */
@Service
public class CustomerService {

    private final CustomerRepository customers;

    public CustomerService(CustomerRepository customers) {
        this.customers = customers;
    }

    @Transactional(readOnly = true)
    public PageResult<Customer> search(ServiceScope scope, String text, PageQuery page) {
        return customers.search(scope.requireDealer(), text, page);
    }

    @Transactional
    public Customer create(ServiceScope scope, String fullName, String phone, String email) {
        return customers.save(Customer.create(scope.requireDealer(), fullName, phone, email));
    }

    @Transactional
    public Customer update(ServiceScope scope, UUID id, long expectedVersion, String fullName, String phone, String email) {
        Customer customer = get(scope, id);
        if (customer.version() != expectedVersion) {
            throw new ConcurrencyConflictException("Müşteri", customer.fullName());
        }
        return customers.save(customer.update(fullName, phone, email));
    }

    /** Başka bayinin müşterisi "bulunamadı" görünür (varlığı bile sızdırılmaz). */
    Customer get(ServiceScope scope, UUID id) {
        UUID dealerId = scope.requireDealer();
        return customers.findById(id).filter(c -> c.dealerId().equals(dealerId))
                .orElseThrow(() -> new NotFoundException("customer", id));
    }
}
