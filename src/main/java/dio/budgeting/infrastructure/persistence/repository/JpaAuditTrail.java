package dio.budgeting.infrastructure.persistence.repository;

import dio.budgeting.domain.audit.AuditEntry;
import dio.budgeting.domain.audit.AuditTrail;
import dio.budgeting.domain.audit.CommandId;
import dio.budgeting.infrastructure.persistence.entity.AuditEntryEntity;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public class JpaAuditTrail implements AuditTrail {
    private final AuditEntryEntityRepository auditEntryEntityRepository;

    public JpaAuditTrail(AuditEntryEntityRepository auditEntryEntityRepository) {
        this.auditEntryEntityRepository = auditEntryEntityRepository;
    }

    @Override
    public void record(AuditEntry entry) {
        auditEntryEntityRepository.save(AuditEntryEntity.from(entry));
    }

    @Override
    public List<AuditEntry> findAllByCommand(CommandId commandId) {
        return auditEntryEntityRepository.findAllByCommandIdOrderById(commandId.uuid())
                .stream()
                .map(AuditEntryEntity::toDomain)
                .toList();
    }
}
