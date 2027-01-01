package dio.budgeting.domain;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TransactionTest {
    @Test
    void should_createTransaction_when_dataIsValid() {
        var transaction = new Transaction("Mercado", 1, Category.GROCERIES);

        assertThat(transaction.getId()).isNotNull();
        assertThat(transaction.getDescription()).isEqualTo("Mercado");
        assertThat(transaction.getAmount()).isEqualTo(1);
        assertThat(transaction.getCategory()).isEqualTo(Category.GROCERIES);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   "})
    void should_rejectTransaction_when_descriptionIsMissing(String description) {
        assertThatThrownBy(() -> new Transaction(description, 8000, Category.GROCERIES))
                .isInstanceOf(InvalidTransactionException.class)
                .hasMessage("A descrição do gasto é obrigatória.");
    }

    @Test
    void should_rejectTransaction_when_descriptionDoesNotFitTheColumn() {
        assertThat(new Transaction("x".repeat(255), 8000, Category.GROCERIES)).isNotNull();
        assertThatThrownBy(() -> new Transaction("x".repeat(256), 8000, Category.GROCERIES))
                .isInstanceOf(InvalidTransactionException.class)
                .hasMessage("A descrição do gasto pode ter no máximo 255 caracteres.");
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1, -8000})
    void should_rejectTransaction_when_amountIsNotPositive(long amount) {
        assertThatThrownBy(() -> new Transaction("Mercado", amount, Category.GROCERIES))
                .isInstanceOf(InvalidTransactionException.class)
                .hasMessage("O valor do gasto precisa ser maior que zero.");
    }

    @Test
    void should_rejectTransaction_when_categoryIsMissing() {
        assertThatThrownBy(() -> new Transaction("Mercado", 8000, null))
                .isInstanceOf(InvalidTransactionException.class)
                .hasMessage("A categoria do gasto é obrigatória.");
    }
}
