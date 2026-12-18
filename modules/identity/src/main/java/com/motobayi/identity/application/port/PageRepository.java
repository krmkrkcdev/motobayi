package com.motobayi.identity.application.port;

import com.motobayi.identity.domain.Page;

import java.util.List;

public interface PageRepository {

    /** sort_order'a göre sıralı. */
    List<Page> findAll();
}
