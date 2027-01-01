package dio.budgeting.application;

import dio.budgeting.domain.audit.AuditEntry;
import dio.budgeting.domain.audit.AuditTrail;
import dio.budgeting.domain.audit.CommandId;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Mostra o que a IA fez em um comando de voz. Não tem {@code @Tool} de propósito: a IA não consulta a própria auditoria.
 */
@Service
public class ReadCommandAuditUseCase {
    private final AuditTrail auditTrail;

    public ReadCommandAuditUseCase(AuditTrail auditTrail) {
        this.auditTrail = auditTrail;
    }

    public List<AuditEntry> execute(CommandId commandId) {
        var entries = auditTrail.findAllByCommand(commandId);
        if (entries.isEmpty()) {
            throw new CommandNotFoundException(commandId);
        }
        return entries;
    }
}
