package dio.budgeting.infrastructure.http;

import dio.budgeting.application.ListTransactionsByCategoryUseCase;
import dio.budgeting.application.PersistTransactionUseCase;
import dio.budgeting.application.ReadCommandAuditUseCase;
import dio.budgeting.domain.Category;
import dio.budgeting.domain.audit.CommandId;
import dio.budgeting.infrastructure.ai.InvalidAudioException;
import dio.budgeting.infrastructure.ai.VoiceAssistant;
import dio.budgeting.infrastructure.http.request.TransactionRequest;
import dio.budgeting.infrastructure.http.response.AuditEntryResponse;
import dio.budgeting.infrastructure.http.response.TransactionResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/transactions")
public class TransactionController {
    static final String COMMAND_ID_HEADER = "X-Command-Id";

    private final PersistTransactionUseCase persistTransactionUseCase;
    private final ListTransactionsByCategoryUseCase listTransactionsByCategoryUseCase;
    private final ReadCommandAuditUseCase readCommandAuditUseCase;
    private final VoiceAssistant voiceAssistant;
    private final MediaType voiceType;

    public TransactionController(PersistTransactionUseCase persistTransactionUseCase,
                                 ListTransactionsByCategoryUseCase listTransactionsByCategoryUseCase,
                                 ReadCommandAuditUseCase readCommandAuditUseCase,
                                 VoiceAssistant voiceAssistant,
                                 @Value("${budgeting.voice.media-type}") MediaType voiceType) {
        this.persistTransactionUseCase = persistTransactionUseCase;
        this.listTransactionsByCategoryUseCase = listTransactionsByCategoryUseCase;
        this.readCommandAuditUseCase = readCommandAuditUseCase;
        this.voiceAssistant = voiceAssistant;
        this.voiceType = voiceType;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TransactionResponse createTransaction(@RequestBody TransactionRequest request) {
        var transaction = persistTransactionUseCase.execute(request.toInput());
        return TransactionResponse.from(transaction);
    }

    @GetMapping("/{category}")
    public List<TransactionResponse> readTransactions(@PathVariable Category category) {
        return listTransactionsByCategoryUseCase.execute(category).stream().map(TransactionResponse::from).toList();
    }

    /** Responde em voz (MP3 com a OpenAI, WAV com o Gemini), ou em texto quando a geração de voz falha. */
    @PostMapping(value = "/ai", consumes = MediaType.MULTIPART_FORM_DATA_VALUE,
            produces = {"audio/mp3", "audio/wav", MediaType.TEXT_PLAIN_VALUE})
    ResponseEntity<?> handleVoiceCommand(@RequestParam("file") MultipartFile file) {
        if (file.isEmpty()) {
            throw new InvalidAudioException("O arquivo de áudio está vazio.");
        }
        var answer = voiceAssistant.handle(file.getResource());
        var response = ResponseEntity.ok().header(COMMAND_ID_HEADER, answer.commandId().uuid().toString());

        if (answer.audio().isEmpty()) {
            return response
                    .contentType(new MediaType(MediaType.TEXT_PLAIN, StandardCharsets.UTF_8))
                    .body(answer.text());
        }
        return response
                .contentType(voiceType)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment()
                                .filename("audio." + voiceType.getSubtype())
                                .build()
                                .toString())
                .body(new ByteArrayResource(answer.audio().get()));
    }

    @GetMapping("/ai/{commandId}/audit")
    public List<AuditEntryResponse> readAudit(@PathVariable UUID commandId) {
        return readCommandAuditUseCase.execute(new CommandId(commandId)).stream().map(AuditEntryResponse::from).toList();
    }
}
