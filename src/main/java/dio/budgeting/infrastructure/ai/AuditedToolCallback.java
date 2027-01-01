package dio.budgeting.infrastructure.ai;

import dio.budgeting.domain.audit.AuditEntry;
import dio.budgeting.domain.audit.AuditTrail;
import dio.budgeting.domain.audit.CommandId;
import org.springframework.ai.chat.model.ToolContext;
import org.springframework.ai.tool.ToolCallback;
import org.springframework.ai.tool.definition.ToolDefinition;
import org.springframework.ai.tool.execution.ToolExecutionException;
import org.springframework.ai.tool.metadata.ToolMetadata;
import org.springframework.transaction.support.TransactionOperations;

/**
 * Envolve uma ferramenta da IA (padrão Decorator) para registrar o que ela recebeu e o que aconteceu.
 *
 * <p>A operação e o registro são salvos na mesma transação do banco. Se o registro falhar, a operação é desfeita, e por
 * isso não existe gasto criado pela IA sem auditoria.
 */
class AuditedToolCallback implements ToolCallback {
    static final String COMMAND_ID = "commandId";

    private final ToolCallback tool;
    private final AuditTrail auditTrail;
    private final TransactionOperations databaseTransaction;

    AuditedToolCallback(ToolCallback tool, AuditTrail auditTrail, TransactionOperations databaseTransaction) {
        this.tool = tool;
        this.auditTrail = auditTrail;
        this.databaseTransaction = databaseTransaction;
    }

    @Override
    public ToolDefinition getToolDefinition() {
        return tool.getToolDefinition();
    }

    @Override
    public ToolMetadata getToolMetadata() {
        return tool.getToolMetadata();
    }

    @Override
    public String call(String input) {
        throw new UnsupportedOperationException("Uma ferramenta auditada precisa saber de qual comando faz parte.");
    }

    @Override
    public String call(String input, ToolContext context) {
        var commandId = (CommandId) context.getContext().get(COMMAND_ID);
        var toolName = getToolDefinition().name();
        try {
            return databaseTransaction.execute(status -> {
                var result = tool.call(input, context);
                auditTrail.record(AuditEntry.toolExecuted(commandId, toolName, input, result));
                return result;
            });
        } catch (ToolExecutionException rejection) {
            auditTrail.record(AuditEntry.toolRejected(commandId, toolName, input, rejection.getMessage()));
            throw rejection; // O Spring AI devolve a mensagem para a IA, que explica o motivo à pessoa.
        }
    }
}
