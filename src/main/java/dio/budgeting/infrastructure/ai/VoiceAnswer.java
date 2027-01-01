package dio.budgeting.infrastructure.ai;

import dio.budgeting.domain.audit.CommandId;

import java.util.Optional;

/**
 * A resposta a um comando de voz.
 *
 * @param commandId para consultar a auditoria do comando
 * @param audio     a resposta falada, ou vazio se a geração de voz falhou
 */
public record VoiceAnswer(CommandId commandId, String text, Optional<byte[]> audio) {
}
