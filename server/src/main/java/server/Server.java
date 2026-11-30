package server;

import com.google.gson.Gson;
import dataaccess.DataAccessException;
import dataaccess.sql.SQLDAO;
import io.javalin.*;
import io.javalin.http.Context;
import io.javalin.websocket.*;
import model.*;
import org.jetbrains.annotations.NotNull;
import service.*;
import websocket.commands.UserGameCommand;
import jakarta.websocket.*;

import java.util.*;

public class Server implements WsConnectHandler, WsMessageHandler, WsCloseHandler {
    private final Services services;
    private final Javalin javalin;
    Map<Integer, ArrayList<Session>> connectionManager = new HashMap<>();

    public Server() {
        services = new Services(new SQLDAO());
        //services = new Services(new MemoryDAO());
        javalin = Javalin.create(config -> config.staticFiles.add("web"))
                //deletes database
                .delete("/db", this::deleteHandler)
        //registers user
                .post("/user", this::registerHandler)
        //logs in
                .post("/session", this::logInHandler)
        //logs out
                .delete("/session", this::logOutHandler)
        //lists the games currently available
                .get("/game", this::showGamesHandler)
        //creates a game
                .post("/game", this::createGameHandler)
        //joins a game
                .put("/game", this::joinHandler)
        //simpleWSConnectionTest
                .ws("/ws", ws -> {
                    ws.onConnect(this);
                    ws.onMessage(this);
                    ws.onClose(this);
                })
        //exceptions
                .exception(DataAccessException.class, this::exceptionHandler);
    }

    //handlers here

    public int run(int desiredPort) {
        javalin.start(desiredPort);
        return javalin.port();
    }

    public void stop() {
        javalin.stop();
    }

    private void exceptionHandler(DataAccessException exception, Context context) {
        context.status(exception.messageToCode());
        context.result(exception.toJson());
    }

    private void registerHandler(Context context) throws DataAccessException {
        UserData userData = new Gson().fromJson(context.body(), UserData.class);
        AuthData authToken = services.registerUser(userData);
        context.result(new Gson().toJson(authToken));
    }

    private void logInHandler(Context context) throws DataAccessException {
        LoginRequest loginRequest = new Gson().fromJson(context.body(), LoginRequest.class);
        AuthData authToken = services.logIn(loginRequest);
        context.result(new Gson().toJson(authToken));
    }

    private void logOutHandler(Context context) throws DataAccessException {
        LogoutRequest logoutRequest = new LogoutRequest(context.header("authorization"));
        services.logOut(logoutRequest);
        context.result(new Gson().toJson(new HashMap<>()));
    }

    private void createGameHandler(Context context) throws DataAccessException {
        String authToken = context.header("authorization");
        CreateGameInput input = new Gson().fromJson(context.body(), CreateGameInput.class);
        CreateGameRequest createGameRequest = new CreateGameRequest(authToken, input.gameName());
        CreateGameResponse gameCreated = services.createNewGame(createGameRequest);
        context.result(new Gson().toJson(gameCreated));
    }

    private void showGamesHandler(Context context) throws DataAccessException {
        String authToken = context.header("authorization");
        Collection<ShowGamesResponse> response = services.viewAllGames(authToken);
        Map<String, Object> gameList = new HashMap<>();
        gameList.put("games", response);
        context.result(new Gson().toJson(gameList));
    }

    private void joinHandler(Context context) throws DataAccessException {
        String authToken = context.header("authorization");
        JoinRequest input = new Gson().fromJson(context.body(), JoinRequest.class);
        services.joinCurrGame(authToken, input);
        context.result(new Gson().toJson(new HashMap<>()));
    }

    private void deleteHandler(Context context) throws DataAccessException {
        services.deleteDatabases();
    }

    @Override
    public void handleConnect(@NotNull WsConnectContext context) throws Exception {
        System.out.println("Connected");
        context.enableAutomaticPings();
    }

    @Override
    public void handleClose(@NotNull WsCloseContext context) throws Exception {
        System.out.println("Closed Connection");
    }

    @Override
    public void handleMessage(@NotNull WsMessageContext context) throws Exception {
        UserGameCommand command = new Gson().fromJson(context.message(), UserGameCommand.class);
        switch (command.getCommandType()) {
            case CONNECT -> services.connect(command);
            case MAKE_MOVE -> services.makeMove(command);
            case LEAVE -> services.leave(command);
            case RESIGN -> services.resign(command);
        }

    }
}
