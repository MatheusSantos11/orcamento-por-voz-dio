package dio.budgeting.infrastructure.persistence.repository;

import dio.budgeting.infrastructure.persistence.entity.AuditEntryEntity;
import org.springframework.data.repository.Repository;

import java.util.List;
import java.util.UUID;

/** Estende {@link Repository}, e não {@code CrudRepository}, para não herdar os métodos que apagam. */
public interface AuditEntryEntityRepository extends Repository<AuditEntryEntity, Long> {
    AuditEntryEntity save(AuditEntryEntity entry);

    List<AuditEntryEntity> findAllByCommandIdOrderById(UUID commandId);
}
