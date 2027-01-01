package dio.budgeting;

import dio.budgeting.support.FakeOpenAi;
import org.springframework.boot.SpringApplication;

/**
 * Sobe a aplicação com banco em memória e a OpenAI simulada, para ver o fluxo sem chave, sem custo e sem Docker.
 *
 * <p>Rode com {@code ./gradlew bootTestRun}. Qualquer áudio é entendido como "Gastei 80 reais no mercado", e a resposta
 * vem em texto.
 */
public class DemoApplication {
    public static void main(String[] args) {
        var openAi = new FakeOpenAi()
                .hears("Gastei 80 reais no mercado")
                .callsTool("persist-transaction", """
                        {"input":{"description":"Mercado","amount":8000,"category":"GROCERIES"}}""")
                .answers("Pronto! Registrei 80 reais em mercado.")
                .failsToSpeak()
                .repeating();

        SpringApplication.from(BudgetingApplication::main)
                .withAdditionalProfiles("test")
                .run("--spring.ai.openai.base-url=" + openAi.url());
    }
}
