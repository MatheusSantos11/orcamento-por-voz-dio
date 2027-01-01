package dio.budgeting;

import dio.budgeting.infrastructure.ai.VoiceAssistant;
import dio.budgeting.infrastructure.persistence.repository.TransactionEntityRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;

import static org.assertj.core.api.Assertions.assertThat;

/** O mesmo fluxo de {@link VoiceCommandTest}, mas com a OpenAI de verdade. Só roda se houver uma chave, e tem custo. */
@SpringBootTest
@EnabledIfEnvironmentVariable(named = "OPENAI_API_KEY", matches = ".+")
class VoiceCommandIT {
    @Autowired
    VoiceAssistant voiceAssistant;

    @Autowired
    TransactionEntityRepository transactions;

    @Test
    void should_saveTransactionOf80Reais_when_realRecordingIsSent() {
        transactions.deleteAll();

        var answer = voiceAssistant.handle(new ClassPathResource("audio/recording-1.m4a"));

        assertThat(answer.text()).isNotBlank();
        assertThat(transactions.findAll()).singleElement()
                .satisfies(transaction -> assertThat(transaction.getAmount()).isEqualTo(8000));
    }
}
