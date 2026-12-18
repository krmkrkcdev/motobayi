package com.motobayi.service.domain;

import com.motobayi.shared.domain.Money;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Ödeyene göre ara toplamlar. Müşteri yalnızca kendi payını öder; garanti payı distribütörden talep edilir. */
public record WorkOrderTotals(Map<Payer, Amounts> byPayer, Amounts total) {

    public record Amounts(Money labor, Money parts, Money vat, Money gross) {
        static Amounts zero() {
            Money z = Money.zero(Money.TRY);
            return new Amounts(z, z, z, z);
        }

        Amounts plus(WorkOrderLine line) {
            Money net = line.net();
            Money vat = line.vat();
            boolean labor = line.type() == WorkOrderLine.Type.LABOR;
            return new Amounts(labor ? this.labor.plus(net) : this.labor, labor ? parts : parts.plus(net),
                    this.vat.plus(vat), gross.plus(net).plus(vat));
        }
    }

    public static WorkOrderTotals of(List<WorkOrderLine> lines) {
        Map<Payer, Amounts> byPayer = new EnumMap<>(Payer.class);
        Amounts total = Amounts.zero();
        for (WorkOrderLine line : lines) {
            byPayer.put(line.payer(), byPayer.getOrDefault(line.payer(), Amounts.zero()).plus(line));
            total = total.plus(line);
        }
        return new WorkOrderTotals(byPayer, total);
    }
}
