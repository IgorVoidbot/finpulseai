package com.finpulse.bill;

import com.finpulse.bill.BillDtos.BillRequest;
import com.finpulse.bill.BillDtos.BillResponse;
import com.finpulse.config.CurrentUserId;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/bills")
public class BillController {

    private final BillService billService;

    public BillController(BillService billService) {
        this.billService = billService;
    }

    @GetMapping
    public List<BillResponse> list(@CurrentUserId UUID userId) {
        return billService.list(userId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public BillResponse create(@CurrentUserId UUID userId, @Valid @RequestBody BillRequest req) {
        return billService.create(userId, req);
    }

    @PutMapping("/{id}")
    public BillResponse update(@CurrentUserId UUID userId, @PathVariable UUID id,
            @Valid @RequestBody BillRequest req) {
        return billService.update(userId, id, req);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@CurrentUserId UUID userId, @PathVariable UUID id) {
        billService.delete(userId, id);
    }
}
