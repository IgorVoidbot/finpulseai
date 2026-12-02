package com.finpulse.transaction;

import com.finpulse.config.CurrentUserId;
import com.finpulse.transaction.TransactionDtos.CreateTransactionRequest;
import com.finpulse.transaction.TransactionDtos.PageResponse;
import com.finpulse.transaction.TransactionDtos.TransactionResponse;
import com.finpulse.transaction.TransactionDtos.UpdateCategoryRequest;
import com.finpulse.transaction.TransactionDtos.UpdateCategoryResponse;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/transactions")
public class TransactionController {

    private final TransactionService transactionService;

    public TransactionController(TransactionService transactionService) {
        this.transactionService = transactionService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TransactionResponse create(@CurrentUserId UUID userId, @Valid @RequestBody CreateTransactionRequest req) {
        return transactionService.createManual(userId, req);
    }

    @GetMapping
    public PageResponse<TransactionResponse> list(
            @CurrentUserId UUID userId,
            @RequestParam(required = false) UUID accountId,
            @RequestParam(required = false) TransactionCategory category,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return transactionService.list(userId, accountId, category, from, to, page, size);
    }

    @PatchMapping("/{id}/category")
    public UpdateCategoryResponse updateCategory(@CurrentUserId UUID userId, @PathVariable UUID id,
            @Valid @RequestBody UpdateCategoryRequest req) {
        return transactionService.updateCategory(userId, id, req);
    }
}
