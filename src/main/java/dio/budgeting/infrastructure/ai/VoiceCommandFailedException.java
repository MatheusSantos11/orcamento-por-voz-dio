package dio.budgeting.infrastructure.ai;

import dio.budgeting.domain.audit.CommandId;
import lombok.Getter;

/** O comando parou no meio. Leva o id para quem chamou poder consultar o que já tinha sido feito. */
@Getter
public class VoiceCommandFailedException extends RuntimeException {
    private final CommandId commandId;

    public VoiceCommandFailedException(CommandId commandId, Throwable cause) {
        super("Não consegui concluir o comando. Consulte a auditoria para ver o que já foi feito antes de repetir.", cause);
        this.commandId = commandId;
    }
}
