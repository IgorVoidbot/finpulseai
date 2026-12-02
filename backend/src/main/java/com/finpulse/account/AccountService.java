package com.finpulse.account;

import com.finpulse.account.AccountDtos.AccountResponse;
import com.finpulse.account.AccountDtos.CreateAccountRequest;
import com.finpulse.account.AccountDtos.UpdateAccountRequest;
import com.finpulse.shared.error.BusinessRuleException;
import com.finpulse.shared.error.NotFoundException;
import com.finpulse.shared.money.Money;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import com.finpulse.shared.event.FinancialDataChanged;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountService {

    private final AccountRepository accounts;
    private final ApplicationEventPublisher events;

    public AccountService(AccountRepository accounts, ApplicationEventPublisher events) {
        this.accounts = accounts;
        this.events = events;
    }

    @Transactional(readOnly = true)
    public List<AccountResponse> list(UUID userId) {
        return accounts.findAllByUserIdOrderByCreatedAtAsc(userId).stream().map(AccountResponse::from).toList();
    }

    @Transactional
    public AccountResponse create(UUID userId, CreateAccountRequest req) {
        validateCardDays(req.type(), req.closingDay(), req.dueDay());
        BigDecimal balance = req.balance() == null ? Money.ZERO : Money.normalize(req.balance());
        Account account = new Account(userId, req.name().trim(), req.type(), balance,
                toShort(req.closingDay()), toShort(req.dueDay()));
        Account saved = accounts.save(account);
        events.publishEvent(new FinancialDataChanged(userId));
        return AccountResponse.from(saved);
    }

    @Transactional
    public AccountResponse update(UUID userId, UUID accountId, UpdateAccountRequest req) {
        Account account = getOwned(userId, accountId);
        validateCardDays(account.getType(), req.closingDay(), req.dueDay());
        account.rename(req.name().trim());
        account.updateBalance(Money.normalize(req.balance()));
        account.updateCardCycle(toShort(req.closingDay()), toShort(req.dueDay()));
        events.publishEvent(new FinancialDataChanged(userId));
        return AccountResponse.from(account);
    }

    /** Carrega uma conta do usuário; conta inexistente ou de outro usuário → 404. */
    @Transactional(readOnly = true)
    public Account getOwned(UUID userId, UUID accountId) {
        return accounts.findByIdAndUserId(accountId, userId)
                .orElseThrow(() -> new NotFoundException("Conta não encontrada."));
    }

    private static void validateCardDays(AccountType type, Integer closingDay, Integer dueDay) {
        boolean isCard = type == AccountType.CREDIT_CARD;
        if (isCard && (closingDay == null || dueDay == null)) {
            throw new BusinessRuleException("Cartão de crédito exige dia de fechamento e dia de vencimento.");
        }
        if (!isCard && (closingDay != null || dueDay != null)) {
            throw new BusinessRuleException("Dia de fechamento e vencimento só se aplicam a cartão de crédito.");
        }
    }

    private static Short toShort(Integer v) {
        return v == null ? null : v.shortValue();
    }
}
