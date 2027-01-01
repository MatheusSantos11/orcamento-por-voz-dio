package dio.budgeting.application;

import dio.budgeting.domain.audit.CommandId;

public class CommandNotFoundException extends RuntimeException {
    public CommandNotFoundException(CommandId commandId) {
        super("Nenhum comando de voz com o id " + commandId.uuid() + ".");
    }
}
