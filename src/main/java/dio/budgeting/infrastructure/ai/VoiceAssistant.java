package dio.budgeting.infrastructure.ai;

import dio.budgeting.application.ListTransactionsByCategoryUseCase;
import dio.budgeting.application.PersistTransactionUseCase;
import dio.budgeting.domain.audit.AuditEntry;
import dio.budgeting.domain.audit.AuditTrail;
import dio.budgeting.domain.audit.CommandId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.audio.transcription.TranscriptionModel;
import org.springframework.ai.audio.tts.TextToSpeechModel;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.support.ToolCallbacks;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Cuida de um comando de voz do começo ao fim: ouve, deixa a IA agir, responde e registra cada passo. */
@Service
public class VoiceAssistant {
    private static final Logger log = LoggerFactory.getLogger(VoiceAssistant.class);

    private final TranscriptionModel transcriptionModel;
    private final ChatClient chatClient;
    private final TextToSpeechModel textToSpeechModel;
    private final AuditTrail auditTrail;

    public VoiceAssistant(TranscriptionModel transcriptionModel,
                          ChatClient.Builder chatClientBuilder,
                          TextToSpeechModel textToSpeechModel,
                          AuditTrail auditTrail,
                          TransactionOperations databaseTransaction,
                          PersistTransactionUseCase persistTransactionUseCase,
                          ListTransactionsByCategoryUseCase listTransactionsByCategoryUseCase,
                          @Value("classpath:prompts/system-message.st") Resource systemPrompt) throws IOException {
        List<ToolCallback> tools = Arrays
                .stream(ToolCallbacks.from(persistTransactionUseCase, listTransactionsByCategoryUseCase))
                .<ToolCallback>map(tool -> new AuditedToolCallback(tool, auditTrail, databaseTransaction))
                .toList();

        this.transcriptionModel = transcriptionModel;
        this.chatClient = chatClientBuilder
                .defaultSystem(systemPrompt.getContentAsString(StandardCharsets.UTF_8))
                .defaultTools(tools.toArray())
                .build();
        this.textToSpeechModel = textToSpeechModel;
        this.auditTrail = auditTrail;
    }

    public VoiceAnswer handle(Resource audio) {
        var commandId = new CommandId();
        var stage = "ouvir o áudio";
        try {
            var command = listen(commandId, audio);
            stage = "executar o comando";
            var answer = ask(commandId, command);
            return new VoiceAnswer(commandId, answer, speak(commandId, answer));
        } catch (InvalidAudioException invalidAudio) {
            throw invalidAudio;
        } catch (RuntimeException failure) {
            // O erro completo fica só no log do servidor: a mensagem do fornecedor da IA pode trazer um pedaço da chave.
            log.error("Erro ao {} no comando {}", stage, commandId.uuid(), failure);
            auditTrail.record(AuditEntry.failure(commandId, "Erro ao " + stage + "."));
            throw new VoiceCommandFailedException(commandId, failure);
        }
    }

    private String listen(CommandId commandId, Resource audio) {
        var command = transcriptionModel.transcribe(audio).strip();
        auditTrail.record(AuditEntry.transcription(commandId, command));
        if (command.isEmpty()) {
            throw new InvalidAudioException("Não entendi o áudio. Tente gravar de novo.");
        }
        return command;
    }

    private String ask(CommandId commandId, String command) {
        var answer = chatClient.prompt()
                .user(command)
                .toolContext(Map.of(AuditedToolCallback.COMMAND_ID, commandId))
                .call()
                .content();
        auditTrail.record(AuditEntry.answer(commandId, answer));
        return answer;
    }

    /** Ficar sem voz não derruba o comando: o gasto já pode ter sido salvo, e a resposta ainda serve em texto. */
    private Optional<byte[]> speak(CommandId commandId, String answer) {
        try {
            return Optional.of(textToSpeechModel.call(answer));
        } catch (RuntimeException failure) {
            log.warn("Erro ao gerar a voz no comando {}", commandId.uuid(), failure);
            auditTrail.record(AuditEntry.failure(commandId, "Erro ao gerar a voz. A resposta foi em texto."));
            return Optional.empty();
        }
    }
}
