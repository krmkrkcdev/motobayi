package com.motobayi.inventory.domain;

/** Stok defterindeki hareket türleri. Defter yalnızca eklenir; düzeltme de yeni bir harekettir. */
public enum MovementType {
    /** Açılış bakiyesi (sistem devreye alınırken). */
    OPENING(true),
    /** Tedarikçiden mal kabul (distribütör merkez deposu). */
    RECEIPT(true),
    TRANSFER_OUT(false),
    TRANSFER_IN(true),
    /** İptal edilen sevkiyatın gönderen depoya geri girişi. */
    TRANSFER_RETURN(true),
    /** İş emrinde kullanılan parçanın düşülmesi. */
    WORK_ORDER_ISSUE(false);

    private final boolean inbound;

    MovementType(boolean inbound) {
        this.inbound = inbound;
    }

    public boolean inbound() {
        return inbound;
    }
}
