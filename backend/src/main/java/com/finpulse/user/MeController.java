package com.finpulse.user;

import com.finpulse.config.CurrentUserId;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/me")
public class MeController {

    private final UserDeletionService deletion;

    public MeController(UserDeletionService deletion) {
        this.deletion = deletion;
    }

    /** Apaga o usuário e todos os dados dele (LGPD). Os tokens emitidos deixam de valer na hora. */
    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteMe(@CurrentUserId UUID userId) {
        deletion.deleteEverything(userId);
    }
}
