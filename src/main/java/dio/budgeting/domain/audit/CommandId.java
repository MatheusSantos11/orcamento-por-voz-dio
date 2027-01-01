package dio.budgeting.domain.audit;

import java.util.UUID;

/** Identifica um comando de voz, do áudio recebido até a resposta. */
public record CommandId(UUID uuid) {
    public CommandId() {
        this(UUID.randomUUID());
    }
}
