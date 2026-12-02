package com.finpulse.portfolio;

import com.finpulse.config.CurrentUserId;
import com.finpulse.portfolio.ContributionDtos.ContributionRequest;
import com.finpulse.portfolio.ContributionDtos.ContributionResponse;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/contributions")
public class ContributionController {

    private final ContributionService contributionService;

    public ContributionController(ContributionService contributionService) {
        this.contributionService = contributionService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ContributionResponse confirm(@CurrentUserId UUID userId, @Valid @RequestBody ContributionRequest req) {
        return contributionService.confirm(userId, req);
    }
}
