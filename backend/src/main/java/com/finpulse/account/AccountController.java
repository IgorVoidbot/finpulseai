package com.finpulse.account;

import com.finpulse.account.AccountDtos.AccountResponse;
import com.finpulse.account.AccountDtos.CreateAccountRequest;
import com.finpulse.account.AccountDtos.ConfirmBalanceRequest;
import com.finpulse.account.AccountDtos.UpdateAccountRequest;
import com.finpulse.config.CurrentUserId;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/accounts")
public class AccountController {

    private final AccountService accountService;

    public AccountController(AccountService accountService) {
        this.accountService = accountService;
    }

    @GetMapping
    public List<AccountResponse> list(@CurrentUserId UUID userId) {
        return accountService.list(userId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AccountResponse create(@CurrentUserId UUID userId, @Valid @RequestBody CreateAccountRequest req) {
        return accountService.create(userId, req);
    }

    @PutMapping("/{id}")
    public AccountResponse update(@CurrentUserId UUID userId, @PathVariable UUID id,
            @Valid @RequestBody UpdateAccountRequest req) {
        return accountService.update(userId, id, req);
    }

    @PutMapping("/{id}/balance")
    public AccountResponse confirmBalance(@CurrentUserId UUID userId, @PathVariable UUID id,
            @Valid @RequestBody ConfirmBalanceRequest req) {
        return accountService.confirmBalance(userId, id, req);
    }
}
