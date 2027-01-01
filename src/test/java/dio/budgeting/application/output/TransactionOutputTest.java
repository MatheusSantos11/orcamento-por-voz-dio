package dio.budgeting.application.output;

import dio.budgeting.domain.Category;
import dio.budgeting.domain.Transaction;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class TransactionOutputTest {
    @ParameterizedTest
    @CsvSource({"8000, 80.0", "1990, 19.9", "1, 0.01"})
    void should_convertCentsToReais_when_transactionIsShown(long cents, double reais) {
        var transaction = new Transaction("Mercado", cents, Category.GROCERIES);

        assertThat(TransactionOutput.from(transaction).value()).isEqualTo(reais);
    }
}
