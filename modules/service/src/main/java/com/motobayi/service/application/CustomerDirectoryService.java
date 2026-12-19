package com.motobayi.service.application;

import com.motobayi.service.api.CustomerDirectory;
import com.motobayi.service.application.port.CustomerRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

@Service
class CustomerDirectoryService implements CustomerDirectory {

    private final CustomerRepository customers;

    CustomerDirectoryService(CustomerRepository customers) {
        this.customers = customers;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<CustomerRef> find(UUID customerId) {
        return customers.findById(customerId).map(c -> new CustomerRef(c.id(), c.dealerId(), c.fullName(), c.phone(), c.email()));
    }
}
