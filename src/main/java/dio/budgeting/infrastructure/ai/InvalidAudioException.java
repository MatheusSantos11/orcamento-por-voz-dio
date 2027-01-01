package dio.budgeting.infrastructure.ai;

/** O áudio enviado não serve: está vazio ou não dá para entender. */
public class InvalidAudioException extends RuntimeException {
    public InvalidAudioException(String message) {
        super(message);
    }
}
