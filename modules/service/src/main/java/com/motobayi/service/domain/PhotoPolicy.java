package com.motobayi.service.domain;

/** İş emrinde fotoğraf kuralı (distribütör politikası). */
public enum PhotoPolicy {
    /** Onaya göndermeden önce en az bir fotoğraf zorunlu. */
    REQUIRED,
    /** Eklenebilir, zorunlu değil. */
    OPTIONAL,
    /** Fotoğraf eklenemez. */
    NONE
}
