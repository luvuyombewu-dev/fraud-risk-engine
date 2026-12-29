package za.co.fraudrisk.replay.application;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.BAD_REQUEST)
public class ReplayRequestValidationException extends RuntimeException {

    public ReplayRequestValidationException(String message) {
        super(message);
    }
}
