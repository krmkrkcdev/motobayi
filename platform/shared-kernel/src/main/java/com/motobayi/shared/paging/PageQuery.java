package com.motobayi.shared.paging;

/**
 * Sayfalama isteği. Sayfa boyutu üstten sınırlıdır: istemci size=100000 göndererek
 * tüm tabloyu tek istekte çekemez (performans ve DoS koruması).
 */
public record PageQuery(int page, int size) {

    public static final int MAX_SIZE = 100;

    public PageQuery {
        if (page < 0) page = 0;
        if (size < 1) size = 20;
        if (size > MAX_SIZE) size = MAX_SIZE;
    }
}
