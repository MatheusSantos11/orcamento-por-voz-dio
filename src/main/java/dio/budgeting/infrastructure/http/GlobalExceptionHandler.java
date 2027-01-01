package dio.budgeting.infrastructure.http;

import dio.budgeting.application.CommandNotFoundException;
import dio.budgeting.domain.InvalidTransactionException;
import dio.budgeting.infrastructure.ai.InvalidAudioException;
import dio.budgeting.infrastructure.ai.VoiceCommandFailedException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class GlobalExceptionHandler {
    @ExceptionHandler({InvalidTransactionException.class, InvalidAudioException.class})
    public ProblemDetail handleInvalidRequest(RuntimeException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, ex.getMessage());
    }

    @ExceptionHandler(CommandNotFoundException.class)
    public ProblemDetail handleCommandNotFound(CommandNotFoundException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler(VoiceCommandFailedException.class)
    public ProblemDetail handleVoiceCommandFailed(VoiceCommandFailedException ex) {
        var problem = ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, ex.getMessage());
        problem.setProperty("commandId", ex.getCommandId().uuid());
        return problem;
    }
}
