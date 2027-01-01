package dio.budgeting.domain.audit;

import java.util.List;

/** Trilha de auditoria da IA. Só cresce: não existe operação para alterar nem apagar. */
public interface AuditTrail {
    void record(AuditEntry entry);

    /** Os passos de um comando, na ordem em que aconteceram. */
    List<AuditEntry> findAllByCommand(CommandId commandId);
}
