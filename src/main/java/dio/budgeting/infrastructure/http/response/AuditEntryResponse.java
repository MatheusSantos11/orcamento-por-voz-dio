package dio.budgeting.infrastructure.http.response;

import dio.budgeting.domain.audit.AuditEntry;
import dio.budgeting.domain.audit.AuditStep;

import java.time.Instant;

public record AuditEntryResponse(Instant moment, AuditStep step, String tool, String input, String output) {
    public static AuditEntryResponse from(AuditEntry entry) {
        return new AuditEntryResponse(entry.moment(), entry.step(), entry.tool(), entry.input(), entry.output());
    }
}
