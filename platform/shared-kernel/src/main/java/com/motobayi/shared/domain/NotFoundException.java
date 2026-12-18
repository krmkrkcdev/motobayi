package com.motobayi.shared.domain;

/** Aranan kayıt yok ya da çağıranın kiracı kapsamında görünmüyor. Web katmanında HTTP 404 olur. */
public class NotFoundException extends DomainException {

    public NotFoundException(String resource, Object id) {
        super(resource + ".not-found", "%s bulunamadı: %s".formatted(resource, id));
    }
}
