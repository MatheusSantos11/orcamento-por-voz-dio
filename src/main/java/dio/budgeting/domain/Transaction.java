package dio.budgeting.domain;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class Transaction {
    private static final int MAX_DESCRIPTION_LENGTH = 255;

    private TransactionId id;
    private String description;
    private long amount;
    private Category category;

    /**
     * Cria um gasto novo. A validação fica aqui, no domínio, porque é por onde todos passam: a API REST e a IA.
     */
    public Transaction(String description, long amount, Category category) {
        if (description == null || description.isBlank()) {
            throw new InvalidTransactionException("A descrição do gasto é obrigatória.");
        }
        if (description.length() > MAX_DESCRIPTION_LENGTH) {
            throw new InvalidTransactionException(
                    "A descrição do gasto pode ter no máximo %d caracteres.".formatted(MAX_DESCRIPTION_LENGTH));
        }
        if (amount <= 0) {
            throw new InvalidTransactionException("O valor do gasto precisa ser maior que zero.");
        }
        if (category == null) {
            throw new InvalidTransactionException("A categoria do gasto é obrigatória.");
        }
        this.id = new TransactionId();
        this.description = description;
        this.amount = amount;
        this.category = category;
    }
}
