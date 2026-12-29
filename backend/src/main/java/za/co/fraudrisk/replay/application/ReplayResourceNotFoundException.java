package za.co.fraudrisk.replay.application;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

@ResponseStatus(HttpStatus.NOT_FOUND)
public class ReplayResourceNotFoundException extends RuntimeException {

    public ReplayResourceNotFoundException(String resource, UUID id) {
        super(resource + " not found: " + id);
    }
}
