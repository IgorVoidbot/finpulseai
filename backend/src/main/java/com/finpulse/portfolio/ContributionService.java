package com.finpulse.portfolio;

import com.finpulse.account.Account;
import com.finpulse.account.AccountRepository;
import com.finpulse.account.AccountType;
import com.finpulse.portfolio.ContributionDtos.ContributionRequest;
import com.finpulse.portfolio.ContributionDtos.ContributionResponse;
import com.finpulse.portfolio.ContributionDtos.ItemRequest;
import com.finpulse.portfolio.ContributionDtos.ItemResponse;
import com.finpulse.shared.error.BusinessRuleException;
import com.finpulse.shared.error.NotFoundException;
import com.finpulse.shared.event.FinancialDataChanged;
import com.finpulse.shared.money.Money;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Registra um aporte executado pelo usuário (PRD §10, {@code POST /contributions}).
 *
 * <ul>
 *   <li>Reserva ({@code RESERVE_LIQUID}): soma ao saldo da conta RESERVE (criada se não existir).</li>
 *   <li>Renda fixa e renda variável: atualiza {@code portfolio_positions}.</li>
 *   <li>Debita o total da conta corrente de origem — senão o Saldo Livre contaria o mesmo dinheiro de novo.</li>
 *   <li>Publica {@link FinancialDataChanged}: o cache do Saldo Livre é invalidado após o commit, respeitando o
 *       contador de geração (uma leitura concorrente iniciada antes não regrava o valor antigo).</li>
 * </ul>
 */
@Service
public class ContributionService {

    static final String DEFAULT_RESERVE_NAME = "Reserva de emergência";

    private final AssetRepository assets;
    private final PortfolioPositionRepository positions;
    private final ContributionRepository contributions;
    private final AccountRepository accounts;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    public ContributionService(AssetRepository assets, PortfolioPositionRepository positions,
            ContributionRepository contributions, AccountRepository accounts, ApplicationEventPublisher events,
            Clock clock) {
        this.assets = assets;
        this.positions = positions;
        this.contributions = contributions;
        this.accounts = accounts;
        this.events = events;
        this.clock = clock;
    }

    @Transactional
    public ContributionResponse confirm(UUID userId, ContributionRequest req) {
        LocalDate date = req.contributionDate() != null ? req.contributionDate() : LocalDate.now(clock);
        if (date.isAfter(LocalDate.now(clock))) {
            throw new BusinessRuleException("A data do aporte não pode estar no futuro.");
        }
        List<Account> userAccounts = accounts.findAllByUserIdOrderByCreatedAtAsc(userId);
        Account from = resolveFromAccount(userId, req.fromAccountId(), userAccounts);

        Set<String> seen = new HashSet<>();
        List<ContributionItem> items = new ArrayList<>();
        List<ItemResponse> responses = new ArrayList<>();
        BigDecimal toReserve = Money.ZERO;
        for (ItemRequest r : req.items()) {
            String ticker = r.ticker().strip().toUpperCase(Locale.ROOT);
            if (!seen.add(ticker)) {
                throw new BusinessRuleException("Ativo repetido no aporte: " + ticker);
            }
            Asset asset = assets.findById(ticker).filter(Asset::isActive)
                    .orElseThrow(() -> new BusinessRuleException("Ativo fora do catálogo: " + ticker));
            BigDecimal amount;
            BigDecimal qty = null;
            BigDecimal price = null;
            if (asset.getKind().isQuoted()) {
                if (r.quantity() == null || r.unitPrice() == null) {
                    throw new BusinessRuleException(ticker + ": informe quantidade e preço unitário.");
                }
                qty = r.quantity().setScale(0);
                price = Money.normalize(r.unitPrice());
                amount = Money.normalize(qty.multiply(price));
            } else {
                if (r.amount() == null) {
                    throw new BusinessRuleException(ticker + ": informe o valor aplicado.");
                }
                amount = Money.normalize(r.amount());
            }

            if (asset.getAssetClass() == AssetClass.RESERVE_LIQUID) {
                toReserve = toReserve.add(amount);
            } else {
                boolean quoted = asset.getKind().isQuoted();
                PortfolioPosition pos = positions.findByUserIdAndTicker(userId, ticker)
                        .orElseGet(() -> new PortfolioPosition(userId, ticker, quoted));
                pos.add(amount, qty);
                positions.save(pos);
            }
            items.add(new ContributionItem(ticker, amount, qty, price));
            responses.add(new ItemResponse(ticker, asset.getAssetClass(), amount, qty, price));
        }

        Contribution saved = contributions.save(new Contribution(userId, date, from == null ? null : from.getId(),
                items));
        BigDecimal reserveBalance = applyToReserve(userId, userAccounts, toReserve);
        if (from != null) {
            from.updateBalance(from.getBalance().subtract(saved.getTotalAmount()));
        }
        events.publishEvent(new FinancialDataChanged(userId));
        return new ContributionResponse(saved.getId(), date, saved.getTotalAmount(), responses,
                from == null ? null : from.getId(), from == null ? null : from.getBalance(), reserveBalance);
    }

    private Account resolveFromAccount(UUID userId, UUID fromAccountId, List<Account> userAccounts) {
        if (fromAccountId != null) {
            Account a = accounts.findByIdAndUserId(fromAccountId, userId)
                    .orElseThrow(() -> new NotFoundException("Conta não encontrada."));
            if (a.getType() != AccountType.CHECKING) {
                throw new BusinessRuleException("O aporte deve sair de uma conta corrente.");
            }
            return a;
        }
        return userAccounts.stream().filter(a -> a.getType() == AccountType.CHECKING).findFirst().orElse(null);
    }

    private BigDecimal applyToReserve(UUID userId, List<Account> userAccounts, BigDecimal amount) {
        Account reserve = userAccounts.stream().filter(a -> a.getType() == AccountType.RESERVE).findFirst()
                .orElse(null);
        if (amount.signum() > 0) {
            if (reserve == null) {
                reserve = accounts.save(new Account(userId, DEFAULT_RESERVE_NAME, AccountType.RESERVE, Money.ZERO,
                        null, null));
            }
            reserve.updateBalance(reserve.getBalance().add(amount));
        }
        return reserve == null ? null : reserve.getBalance();
    }
}
