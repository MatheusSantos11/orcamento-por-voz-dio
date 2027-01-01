package dio.budgeting.domain.audit;

import java.time.Instant;

/**
 * Uma linha da trilha de auditoria.
 *
 * @param tool   ferramenta que a IA chamou, quando o passo é uma ferramenta
 * @param input  o que a IA mandou para a ferramenta
 * @param output o texto transcrito, o resultado da ferramenta, o motivo da recusa ou a resposta final
 */
public record AuditEntry(CommandId commandId, Instant moment, AuditStep step, String tool, String input, String output) {

    public static AuditEntry transcription(CommandId commandId, String text) {
        return new AuditEntry(commandId, Instant.now(), AuditStep.TRANSCRIPTION, null, null, text);
    }

    public static AuditEntry toolExecuted(CommandId commandId, String tool, String input, String result) {
        return new AuditEntry(commandId, Instant.now(), AuditStep.TOOL_EXECUTED, tool, input, result);
    }

    public static AuditEntry toolRejected(CommandId commandId, String tool, String input, String reason) {
        return new AuditEntry(commandId, Instant.now(), AuditStep.TOOL_REJECTED, tool, input, reason);
    }

    public static AuditEntry answer(CommandId commandId, String text) {
        return new AuditEntry(commandId, Instant.now(), AuditStep.ANSWER, null, null, text);
    }

    public static AuditEntry failure(CommandId commandId, String error) {
        return new AuditEntry(commandId, Instant.now(), AuditStep.FAILURE, null, null, error);
    }
}
