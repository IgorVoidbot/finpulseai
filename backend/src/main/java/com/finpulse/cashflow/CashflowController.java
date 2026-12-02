package com.finpulse.cashflow;

import com.finpulse.config.CurrentUserId;
import com.finpulse.engine.cashflow.SafeBalanceBreakdown;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/cashflow")
public class CashflowController {

    private final CashflowService cashflowService;

    public CashflowController(CashflowService cashflowService) {
        this.cashflowService = cashflowService;
    }

    /** Saldo Livre Real de hoje com o detalhamento de cada dedução (PRD §4.1). */
    @GetMapping("/safe-balance")
    public SafeBalanceBreakdown safeBalance(@CurrentUserId UUID userId) {
        return cashflowService.safeBalance(userId);
    }
}
