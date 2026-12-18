package com.motobayi.shared.paging;

import java.util.List;
import java.util.function.Function;

/**
 * Framework'ten bağımsız sayfa sonucu. Spring Data'nın {@code Page} tipini API'ye sızdırmıyoruz;
 * JSON şekli bizim kontrolümüzde ve sürümler arasında sabit kalır.
 */
public record PageResult<T>(List<T> content, int page, int size, long totalElements) {

    public int totalPages() {
        return size == 0 ? 0 : (int) Math.ceil((double) totalElements / size);
    }

    public <R> PageResult<R> map(Function<T, R> mapper) {
        return new PageResult<>(content.stream().map(mapper).toList(), page, size, totalElements);
    }
}
