package com.motobayi.accounting.domain;

/** Faturanın nereden doğduğu. Olaydan gelen taslakların kaynağı tekildir: aynı olay iki kez gelse de tek taslak oluşur. */
public enum SourceType {
    MANUAL, WORK_ORDER, WARRANTY_CLAIM, TRANSFER, RETURN;

    public boolean automatic() {
        return this == WORK_ORDER || this == WARRANTY_CLAIM || this == TRANSFER;
    }
}
