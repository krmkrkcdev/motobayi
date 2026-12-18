package com.motobayi.shared.paging;

import java.util.List;
import java.util.function.Function;

/** Sayfalı API yanıtlarının tek JSON şekli (tüm modüller aynı formatı döner). */
public record PageResponse<T>(List<T> content, int page, int size, long totalElements, int totalPages) {

    public static <S, T> PageResponse<T> of(PageResult<S> result, Function<S, T> mapper) {
        return new PageResponse<>(result.content().stream().map(mapper).toList(),
                result.page(), result.size(), result.totalElements(), result.totalPages());
    }
}
