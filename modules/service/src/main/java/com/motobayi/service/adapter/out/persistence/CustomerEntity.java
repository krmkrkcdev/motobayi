package com.motobayi.service.adapter.out.persistence;

import com.motobayi.service.domain.Customer;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.util.UUID;

@Entity
@Table(name = "customer")
class CustomerEntity {

    @Id
    private UUID id;
    private UUID dealerId;
    private String fullName;
    private String phone;
    private String email;
    @Version
    private Long version;

    protected CustomerEntity() {
    }

    static CustomerEntity newFrom(Customer c) {
        CustomerEntity e = new CustomerEntity();
        e.id = c.id();
        e.dealerId = c.dealerId();
        e.apply(c);
        return e;
    }

    void apply(Customer c) {
        fullName = c.fullName();
        phone = c.phone();
        email = c.email();
    }

    long version() {
        return version == null ? 0 : version;
    }

    Customer toDomain() {
        return new Customer(id, dealerId, fullName, phone, email, version());
    }
}
