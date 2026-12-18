package com.motobayi.identity.api;

/** Diğer modüllerin "şu an kim işlem yapıyor?" sorusunu sorduğu giriş noktası. */
public interface CurrentUserProvider {

    /** @throws IllegalStateException kimliği doğrulanmış bir istek dışında çağrılırsa */
    CurrentUser current();
}
