package service;

import chess.ChessGame;
import chess.ChessPosition;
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
            return craftErrors("Auth Token or Game ID is bad");
        }
        try {
            AuthData authData = dataAccess.getAuth(new AuthData(null, command.getAuthToken()));
            ChessGame game = dataAccess.getGame(command.getGameID()).game();
            ServerMessage message = new LoadGameMessage(ServerMessage.ServerMessageType.LOAD_GAME,
                    game, command.getRole());
            ServerMessage notification = new NotifyGameMessage(
                    ServerMessage.ServerMessageType.NOTIFICATION,
                    authData.username() + " has joined the game as " + command.getRole());
            messages.add(message);
            messages.add(notification);
        } catch (DataAccessException ex) {
            return craftErrors("Auth Token is bad");
        }
        return messages;
    }

    public ArrayList<ServerMessage> makeMove(MakeMoveCommand command) throws Exception {
        ArrayList<ServerMessage> messages = new ArrayList<>();
        GameData gameData = dataAccess.getGame(command.getGameID());
        ChessGame game = dataAccess.getGame(command.getGameID()).game();
        if (game.isGameFinished()) {
            return craftErrors("cannot make moves on a finished game");
        }
        try {
            validAuthToken(new AuthData(null, command.getAuthToken()));
        }  catch (DataAccessException ex) {
            return craftErrors("Bad Auth Token");
        }
        ChessGame.TeamColor color;
        ChessGame.TeamColor enemyColor;
        String role;
        String enemyName;
        AuthData authData = dataAccess.getAuth(new AuthData(null, command.getAuthToken()));
        String username = authData.username();
        if (gameData.blackUsername() != null && gameData.blackUsername().equals(username)) {
            color = ChessGame.TeamColor.BLACK;
            enemyColor = ChessGame.TeamColor.WHITE;
            role = "black";
            enemyName = gameData.whiteUsername();
        } else if (gameData.whiteUsername() != null && gameData.whiteUsername().equals(username)) {
            color = ChessGame.TeamColor.WHITE;
            enemyColor = ChessGame.TeamColor.BLACK;
            role = "white";
            enemyName = gameData.blackUsername();
        } else {
            return craftErrors("Not playing as a color, can't make moves");
        }
        if (game.getBoard().getPiece(command.getMove().getStartPosition()).getTeamColor() != color) {
            return craftErrors("You can only move your own color pieces");
        }
        if (game.getTeamTurn() != color) {
            return craftErrors("You can only play on your own turn.");
        }
        try {
            game.makeMove(command.getMove());
            dataAccess.updateGame(new GameData(gameData.gameID(), gameData.whiteUsername(),
                    gameData.blackUsername(), gameData.gameName(), game));
            LoadGameMessage loadGame = new LoadGameMessage(ServerMessage.ServerMessageType.LOAD_GAME, game, role);
            messages.add(loadGame);
            ChessPosition start = command.getMove().getStartPosition();
            String col =  String.valueOf((char) ('a' + start.getColumn() - 1));
            String row = Integer.toString(start.getRow());
            ChessPosition end = command.getMove().getEndPosition();
            String endCol = String.valueOf((char) ('a' + end.getColumn() - 1));
            String endRow = Integer.toString(end.getRow());
            NotifyGameMessage moveMade = new NotifyGameMessage(ServerMessage.ServerMessageType.NOTIFICATION,
                    authData.username() + " moved " + col + row + " to " + endCol + endRow);
            messages.add(moveMade);
            if (game.isInCheckmate(enemyColor)) {
                game.gameFinished();
                NotifyGameMessage checkmateMade = new NotifyGameMessage(
                        ServerMessage.ServerMessageType.NOTIFICATION,  enemyName + " is in checkmate!");
                messages.add(checkmateMade);
            } else if (game.isInStalemate(enemyColor)) {
                game.gameFinished();
                NotifyGameMessage stalemateMade = new NotifyGameMessage(
                        ServerMessage.ServerMessageType.NOTIFICATION, enemyName + " is in stalemate!");
                messages.add(stalemateMade);
            } else if (game.isInCheck(enemyColor)) {
            NotifyGameMessage checkMade = new NotifyGameMessage(
                    ServerMessage.ServerMessageType.NOTIFICATION, enemyName + " is in check!");
            messages.add(checkMade);
            }
            dataAccess.updateGame(new GameData(gameData.gameID(), gameData.whiteUsername(),
                    gameData.blackUsername(), gameData.gameName(), game));
        } catch (InvalidMoveException ex) {
            return craftErrors("Move is invalid");
        }
        return messages;
    }

    public ArrayList<ServerMessage> leave(UserGameCommand command) {
        ArrayList<ServerMessage> messages = new ArrayList<>();
        try {
            validAuthToken(new AuthData(null, command.getAuthToken()));
        } catch (DataAccessException ex) {
            return craftErrors("Invalid Auth Token");
        }
        try {
            GameData gameData = dataAccess.getGame(command.getGameID());
            AuthData authData = dataAccess.getAuth(new AuthData(null, command.getAuthToken()));
            GameData updateGame = gameData;
            if (gameData.whiteUsername() != null && gameData.whiteUsername().equals(authData.username())) {
                updateGame = new GameData(gameData.gameID(), null,
                        gameData.blackUsername(), gameData.gameName(), gameData.game());
            } else if (gameData.blackUsername() != null && gameData.blackUsername().equals(authData.username())) {
                updateGame = new GameData(gameData.gameID(), gameData.whiteUsername(),
                        null, gameData.gameName(), gameData.game());
            }
            dataAccess.updateGame(updateGame);
            ServerMessage leave = new NotifyGameMessage(ServerMessage.ServerMessageType.NOTIFICATION,
                    authData.username() + " has left the game.");
            messages.add(leave);
        } catch (DataAccessException ex) {
            return craftErrors("Invalid game ID");
        }
        return messages;

    }

    public ArrayList<ServerMessage> resign(UserGameCommand command) {
        ArrayList<ServerMessage> messages = new ArrayList<>();
        try {
            validAuthToken(new AuthData(null, command.getAuthToken()));
        } catch (DataAccessException ex) {
            return craftErrors("Invalid auth token");
        }
        GameData gameData;
        try {
            AuthData authData = dataAccess.getAuth(new AuthData(null, command.getAuthToken()));
            gameData = dataAccess.getGame(command.getGameID());
            ChessGame game = gameData.game();
            boolean whiteCheck = true;
            boolean blackCheck = true;
            if (gameData.blackUsername() == null || !gameData.blackUsername().equals(authData.username())) {
                blackCheck = false;
            }
            if (gameData.whiteUsername() == null || !gameData.whiteUsername().equals(authData.username())) {
                whiteCheck = false;
            }
            if (!blackCheck && !whiteCheck) {
                return craftErrors("Cannot resign if you are an observer");
            }
            if (game.isGameFinished()) {
                return craftErrors("cannot resign on a finished game");
            }
            game.gameFinished();
            dataAccess.updateGame(new GameData(gameData.gameID(), gameData.whiteUsername(),
                    gameData.blackUsername(), gameData.gameName(), game));
            ServerMessage resigned = new NotifyGameMessage(ServerMessage.ServerMessageType.NOTIFICATION, authData.username() + " has resigned.");
            messages.add(resigned);
        } catch (DataAccessException ex) {
            return craftErrors("Invalid gameID");
        }
        return messages;
    }

    private ArrayList<ServerMessage> craftErrors(String message) {
        ArrayList<ServerMessage> messages = new ArrayList<>();
        ErrorServerMessage error = new ErrorServerMessage(
                ServerMessage.ServerMessageType.ERROR, message);
        messages.add(error);
        return messages;
    }
}


