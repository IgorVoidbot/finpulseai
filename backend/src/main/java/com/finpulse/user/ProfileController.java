package com.finpulse.user;

import com.finpulse.config.CurrentUserId;
import com.finpulse.user.ProfileDtos.ProfileResponse;
import com.finpulse.user.ProfileDtos.UpdateProfileRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/profile")
public class ProfileController {

    private final ProfileService profileService;

    public ProfileController(ProfileService profileService) {
        this.profileService = profileService;
    }

    @GetMapping
    public ProfileResponse get(@CurrentUserId UUID userId) {
        return profileService.get(userId);
    }

    @PutMapping
    public ProfileResponse update(@CurrentUserId UUID userId, @Valid @RequestBody UpdateProfileRequest req) {
        return profileService.update(userId, req);
    }
}
