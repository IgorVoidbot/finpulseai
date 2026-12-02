package com.finpulse.ingestion;

import com.finpulse.config.CurrentUserId;
import com.finpulse.ingestion.ImportService.ImportResult;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/imports")
public class ImportController {

    private final ImportService importService;

    public ImportController(ImportService importService) {
        this.importService = importService;
    }

    /**
     * Upload de extrato CSV/OFX. O arquivo é processado em memória e descartado (PRD §7).
     *
     * @param format            CSV ou OFX; se omitido, detecta pelo conteúdo
     * @param positiveIsExpense só CSV: compras com valor positivo (padrão: true para cartão de crédito)
     */
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ImportResult importStatement(
            @CurrentUserId UUID userId,
            @RequestPart("file") MultipartFile file,
            @RequestParam UUID accountId,
            @RequestParam(required = false) ImportFormat format,
            @RequestParam(required = false) Boolean positiveIsExpense) {
        try {
            return importService.importStatement(userId, accountId, file.getBytes(), format, positiveIsExpense);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
