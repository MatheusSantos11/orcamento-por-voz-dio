package dio.budgeting.domain;

/** O gasto não pode ser salvo. A mensagem explica o motivo para a pessoa, e também para a IA. */
public class InvalidTransactionException extends RuntimeException {
    public InvalidTransactionException(String message) {
        super(message);
    }
}
