package websocket.messages;

import java.util.Objects;

public class ErrorServerMessage extends ServerMessage {

    private final String errorMessage;

    public ErrorServerMessage(ServerMessageType type, String error) {
        super(type);
        this.errorMessage = error;
    }

    public String getError() {
        return this.errorMessage;
    }

    @Override
    public boolean equals(Object o) {
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        if (!super.equals(o)) {
            return false;
        }
        ErrorServerMessage that = (ErrorServerMessage) o;
        return Objects.equals(errorMessage, that.errorMessage);
    }

    @Override
    public int hashCode() {
        return Objects.hash(super.hashCode(), errorMessage);
    }
}
