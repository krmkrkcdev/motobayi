package com.motobayi.accounting.domain;

/** Faturanın dış muhasebe programına aktarım durumu. */
public enum ExportStatus {
    /** Aktarım sürüyor (ya da uygulama aktarım sırasında durdu; olay yeniden gelince tamamlanır). */
    PENDING,
    EXPORTED,
    /** Dayanıklılık katmanının tüm denemeleri başarısız; kullanıcı "yeniden dene" diyebilir. */
    FAILED
}
