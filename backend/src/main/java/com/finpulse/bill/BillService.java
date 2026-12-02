package com.finpulse.bill;

import com.finpulse.bill.BillDtos.BillRequest;
import com.finpulse.bill.BillDtos.BillResponse;
import com.finpulse.shared.error.BusinessRuleException;
import com.finpulse.shared.error.NotFoundException;
import com.finpulse.shared.event.FinancialDataChanged;
import com.finpulse.shared.money.Money;
import com.finpulse.shared.text.TextNormalizer;
import java.util.List;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class BillService {

    private final RecurringBillRepository bills;
    private final ApplicationEventPublisher events;

    public BillService(RecurringBillRepository bills, ApplicationEventPublisher events) {
        this.bills = bills;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public List<BillResponse> list(UUID userId) {
        return bills.findAllByUserIdOrderByDueDayAscNameAsc(userId).stream().map(BillResponse::from).toList();
    }

    @Transactional
    public BillResponse create(UUID userId, BillRequest req) {
        RecurringBill bill = new RecurringBill(userId);
        apply(bill, req);
        bills.save(bill);
        events.publishEvent(new FinancialDataChanged(userId));
        return BillResponse.from(bill);
    }

    @Transactional
    public BillResponse update(UUID userId, UUID billId, BillRequest req) {
        RecurringBill bill = load(userId, billId);
        apply(bill, req);
        events.publishEvent(new FinancialDataChanged(userId));
        return BillResponse.from(bill);
    }

    @Transactional
    public void delete(UUID userId, UUID billId) {
        bills.delete(load(userId, billId));
        events.publishEvent(new FinancialDataChanged(userId));
    }

    private RecurringBill load(UUID userId, UUID billId) {
        return bills.findByIdAndUserId(billId, userId)
                .orElseThrow(() -> new NotFoundException("Conta fixa não encontrada."));
    }

    private static void apply(RecurringBill bill, BillRequest req) {
        String keyword = null;
        if (req.matchKeyword() != null && !req.matchKeyword().isBlank()) {
            keyword = TextNormalizer.normalize(req.matchKeyword());
            if (keyword.length() < 3) {
                throw new BusinessRuleException("A palavra-chave precisa ter pelo menos 3 letras ou números.");
            }
        }
        bill.update(req.name().strip(), Money.normalize(req.amount()), req.dueDay().shortValue(),
                req.paymentMethod(), keyword, req.active() == null || req.active());
    }
}
