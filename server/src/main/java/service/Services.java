package service;

import chess.ChessGame;
import chess.InvalidMoveException;
import dataaccess.DAO;
import dataaccess.DataAccessException;
import model.*;
import websocket.commands.ConnectGameCommand;
import websocket.commands.MakeMoveCommand;
import websocket.commands.UserGameCommand;
import websocket.messages.ErrorServerMessage;
import websocket.messages.LoadGameMessage;
import websocket.messages.NotifyGameMessage;
import websocket.messages.ServerMessage;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Locale;

public class Services {

    final private DAO dataAccess;

    public Services(DAO dataAccess) {
        this.dataAccess = dataAccess;
    }

    public AuthData registerUser(UserData user) throws DataAccessException {
        if (user.password() == null || user.email()==null || user.username() == null) {
            throw new DataAccessException("bad request");
        }
        if (dataAccess.getUser(user) != null)  {
            throw new DataAccessException("Already taken");
        }
        dataAccess.createUser(user);
        return dataAccess.createAuth(user);
    }

    public AuthData logIn(LoginRequest loginRequest) throws DataAccessException {
        if (loginRequest.password() == null || loginRequest.username() == null) {
            throw new DataAccessException("bad request");
        }
        UserData existingUser = dataAccess.getUser(new UserData(loginRequest.username(),
                loginRequest.password(), ""));
        if (existingUser == null)  {
            throw new DataAccessException("unauthorized");
        }
        return dataAccess.createAuth(existingUser);
    }

    public void logOut(LogoutRequest logoutRequest)  throws DataAccessException {
        AuthData authToken = new AuthData("", logoutRequest.authToken());
        validAuthToken(authToken);
        dataAccess.deleteAuth(authToken);
    }

    public CreateGameResponse createNewGame(CreateGameRequest createGameRequest) throws DataAccessException {
        if (createGameRequest.gameName() == null) {
            throw new DataAccessException("bad request");
        }
        AuthData authToken = new AuthData("", createGameRequest.authToken());
        validAuthToken(authToken);
        int gameID = dataAccess.createNewGame(createGameRequest.gameName());
        return new CreateGameResponse(gameID);

    }

    public Collection<ShowGamesResponse> viewAllGames(String request) throws DataAccessException {
        AuthData authToken = new AuthData("", request);
        validAuthToken(authToken);
        var gameList = dataAccess.listAllGames();
        ArrayList<ShowGamesResponse> games = new ArrayList<>();
        for (var value : gameList.values()) {
            ShowGamesResponse response = new ShowGamesResponse(value.gameID(),
                    value.whiteUsername(), value.blackUsername(), value.gameName());
            games.add(response);
        }
        return games;
    }

    public void joinCurrGame(String authToken, JoinRequest request)  throws DataAccessException {
        if (request.gameID() == null || request.playerColor() == null) {
            throw new DataAccessException("bad request");
        }
        AuthData authData = new AuthData("", authToken);
        validAuthToken(authData);
        GameData game = dataAccess.getGame(request.gameID());
        if (game == null) {
            throw new DataAccessException("bad request");
        }
        GameData updateGame;
        if (request.playerColor().equalsIgnoreCase("BLACK")) {
            if (game.blackUsername() != null) {
                throw new DataAccessException("Already taken");
            }
            updateGame = new GameData(request.gameID(), game.whiteUsername(),
                    dataAccess.getAuth(authData).username(), game.gameName(), game.game());
        } else if (request.playerColor().equalsIgnoreCase("WHITE")) {
            if (game.whiteUsername() != null) {
                throw new DataAccessException("Already taken");

            }
            updateGame = new GameData(request.gameID(), dataAccess.getAuth(authData).username(),
                    game.blackUsername(), game.gameName(), game.game());
        } else if (request.playerColor().equalsIgnoreCase("observer")) {
            updateGame = new GameData(request.gameID(), game.whiteUsername(),
                    game.blackUsername(), game.gameName(), game.game());
        } else {
            throw new DataAccessException("bad request");
        }
        dataAccess.updateGame(updateGame);
    }

    public void deleteDatabases()  throws DataAccessException {
        dataAccess.clearAllDatabases();
    }

    public void validAuthToken(AuthData authToken) throws DataAccessException {
        if (dataAccess.getAuth(authToken) == null) {
            throw new DataAccessException("unauthorized");
        }
    }

    public ArrayList<ServerMessage> connect(ConnectGameCommand command) throws DataAccessException {
        ArrayList<ServerMessage> messages = new ArrayList<>();
        try {
            AuthData tempAuth = new AuthData(null, command.getAuthToken());
            validAuthToken(tempAuth);
            if (dataAccess.getGame(command.getGameID()) == null) {
                throw new Exception("Error: no game found");
            }
        } catch (Exception ex) {
            ServerMessage error = new ErrorServerMessage(
                    ServerMessage.ServerMessageType.ERROR, "Auth Token or Game ID is bad");
            messages.add(error);
            return messages;
        }
        ChessGame game = dataAccess.getGame(command.getGameID()).game();
        ServerMessage message = new LoadGameMessage(ServerMessage.ServerMessageType.LOAD_GAME,
                game, command.getRole());
        ServerMessage notification = new NotifyGameMessage(
                ServerMessage.ServerMessageType.NOTIFICATION,
                command.getUser() + " has joined the game as " + command.getRole());
        messages.add(message);
        messages.add(notification);
        return messages;
    }

    public ArrayList<ServerMessage> makeMove(MakeMoveCommand command) throws Exception{
        ArrayList<ServerMessage> messages = new ArrayList<>();
        ChessGame game = dataAccess.getGame(command.getGameID()).game();
        try {
            validAuthToken(new AuthData(null, command.getAuthToken()));
            game.makeMove(command.getMove());
        } catch (InvalidMoveException ex) {
            ErrorServerMessage error = new ErrorServerMessage(
                    ServerMessage.ServerMessageType.ERROR, "Invalid Move");
            messages.add(error);
            return messages;
        } catch (DataAccessException ex) {
            ErrorServerMessage error = new ErrorServerMessage(
                    ServerMessage.ServerMessageType.ERROR, "Bad Auth Token");
            messages.add(error);
            return messages;
        }
        return messages;
    }

    public void leave(UserGameCommand command) {

    }

    public void resign(UserGameCommand command) {

    }
}


