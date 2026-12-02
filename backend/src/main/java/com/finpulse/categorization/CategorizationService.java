package com.finpulse.categorization;

import com.finpulse.shared.error.BusinessRuleException;
import com.finpulse.shared.text.TextNormalizer;
import com.finpulse.transaction.TransactionCategory;
import com.finpulse.transaction.TransactionRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CategorizationService {

    private final Categorizer categorizer = Categorizer.withDefaultRules();
    private final CategorizationRuleRepository rules;
    private final TransactionRepository transactions;

    public CategorizationService(CategorizationRuleRepository rules, TransactionRepository transactions) {
        this.rules = rules;
        this.transactions = transactions;
    }

    /** Regras do usuário carregadas uma vez por operação (ex.: uma importação inteira). */
    @Transactional(readOnly = true)
    public List<Categorizer.Rule> userRules(UUID userId) {
        return rules.findAllByUserId(userId).stream().map(CategorizationRule::toRule).toList();
    }

    public Categorizer.Result categorize(String normalizedDescription, BigDecimal amount,
            List<Categorizer.Rule> userRules) {
        return categorizer.categorize(normalizedDescription, amount, userRules);
    }

    public record LearnResult(String keyword, int reappliedCount) {
    }

    /**
     * Cria ou atualiza a regra do usuário e a reaplica às transações existentes (exceto as categorizadas
     * manualmente). Observação: a reaplicação usa só esta palavra-chave; não recalcula a prioridade entre
     * regras do usuário com palavras mais longas que já casavam com as mesmas transações.
     */
    @Transactional
    public LearnResult learn(UUID userId, String rawKeyword, TransactionCategory category) {
        String keyword = TextNormalizer.normalize(rawKeyword);
        if (keyword.length() < 3) {
            throw new BusinessRuleException("A palavra-chave precisa ter pelo menos 3 letras ou números.");
        }
        if (category == TransactionCategory.UNCATEGORIZED) {
            throw new BusinessRuleException("Não é possível criar regra para 'sem categoria'.");
        }
        rules.findByUserIdAndKeyword(userId, keyword)
                .ifPresentOrElse(r -> r.changeCategory(category),
                        () -> rules.save(new CategorizationRule(userId, keyword, category)));
        // keyword contém só [A-Z0-9 ] após normalização: sem metacaracteres de LIKE.
        int count = transactions.applyUserRule(userId, "% " + keyword + " %", category);
        return new LearnResult(keyword, count);
    }
}
