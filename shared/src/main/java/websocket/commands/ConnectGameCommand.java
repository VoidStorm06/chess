package websocket.commands;

import java.util.Objects;

public class ConnectGameCommand extends UserGameCommand {

    private final String role;

    public ConnectGameCommand(CommandType commandType, String authToken,
                              Integer gameID, String role) {
        super(commandType, authToken, gameID);
        this.role = role;
    }

    public String getRole() {
        return this.role;
    }

    @Override
    public boolean equals(Object o) {
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        if (!super.equals(o)) {
            return false;
        }
        ConnectGameCommand that = (ConnectGameCommand) o;
        return  Objects.equals(role, that.role);
    }

    @Override
    public int hashCode() {
        return Objects.hash(super.hashCode(), role);
    }
}
