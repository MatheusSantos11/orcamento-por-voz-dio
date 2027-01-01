package dio.budgeting.infrastructure.persistence.entity;

import dio.budgeting.domain.audit.AuditEntry;
import dio.budgeting.domain.audit.AuditStep;
import dio.budgeting.domain.audit.CommandId;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.Length;
import org.hibernate.annotations.Immutable;

import java.time.Instant;
import java.util.UUID;

/** {@code @Immutable} faz o Hibernate ignorar qualquer alteração em uma linha que já foi gravada. */
@Entity
@Immutable
@Getter
@AllArgsConstructor
@NoArgsConstructor
public class AuditEntryEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private UUID commandId;
    private Instant moment;

    @Enumerated(EnumType.STRING)
    private AuditStep step;
    private String tool;

    @Column(length = Length.LONG32)
    private String input;

    @Column(length = Length.LONG32)
    private String output;

    public static AuditEntryEntity from(AuditEntry entry) {
        return new AuditEntryEntity(
                null,
                entry.commandId().uuid(),
                entry.moment(),
                entry.step(),
                entry.tool(),
                entry.input(),
                entry.output());
    }

    public AuditEntry toDomain() {
        return new AuditEntry(new CommandId(commandId), moment, step, tool, input, output);
    }
}
