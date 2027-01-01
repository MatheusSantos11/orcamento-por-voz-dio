package dio.budgeting.domain.audit;

/** Os passos de um comando de voz que ficam registrados. */
public enum AuditStep {
    /** O texto que saiu do áudio. */
    TRANSCRIPTION,

    /** A IA usou uma ferramenta, e a operação foi feita. */
    TOOL_EXECUTED,

    /** A IA tentou usar uma ferramenta, e a aplicação recusou. */
    TOOL_REJECTED,

    /** O que foi respondido à pessoa. */
    ANSWER,

    /** O comando parou no meio por um erro. */
    FAILURE,
}
