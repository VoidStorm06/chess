package websocket.messages;

import chess.ChessGame;

import java.util.Objects;

public class LoadGameMessage extends ServerMessage{

    ChessGame game;
    String role;

    public LoadGameMessage(ServerMessageType type, ChessGame game, String role) {
        super(type);
        this.game = game;
        this.role = role;
    }

    public ChessGame getGame() {
        return this.game;
    }

    public String getRole() {return this.role; }

    @Override
    public boolean equals(Object o) {
        if (o == null || getClass() != o.getClass()) {
            return false;
        }
        if (!super.equals(o)) {
            return false;
        }
        LoadGameMessage that = (LoadGameMessage) o;
        return Objects.equals(game, that.game);
    }

    @Override
    public int hashCode() {
        return Objects.hash(super.hashCode(), game);
    }
}
