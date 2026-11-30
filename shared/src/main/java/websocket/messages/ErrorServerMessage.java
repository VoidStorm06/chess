package websocket.messages;

import java.util.Objects;

public class ErrorServerMessage extends ServerMessage {

    private final String error;

    public ErrorServerMessage(ServerMessageType type, String error) {
        super(type);
        this.error = error;
    }

    public String getError() {
        return this.error;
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
        return Objects.equals(error, that.error);
    }

    @Override
    public int hashCode() {
        return Objects.hash(super.hashCode(), error);
    }
}
