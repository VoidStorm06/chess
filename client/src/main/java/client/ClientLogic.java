package client;

import chess.*;

import model.*;
import websocket.commands.MakeMoveCommand;
import websocket.commands.UserGameCommand;
import websocket.messages.ErrorServerMessage;
import websocket.messages.LoadGameMessage;
import websocket.messages.NotifyGameMessage;
import websocket.messages.ServerMessage;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Objects;
import java.util.Scanner;

import static ui.EscapeSequences.*;

public class ClientLogic implements ServerMessageObserver{
    private String user = null;
    private final ServerFacade serverFacade;
    boolean loggedIn = false;
    boolean inGame = false;
    private String authToken;
    private int currGameId;
    private ChessGame game;
    String role;

    public ClientLogic(String url) throws Exception{
        try {
            serverFacade = new ServerFacade(url, this);
            currGameId = -1;
        } catch (Exception ex) {
            throw new RuntimeException("Couldn't make Server Facade Connection");
        }
    }

    @Override
    public void notify(ServerMessage message) {
        switch (message.getServerMessageType()) {
            case LOAD_GAME -> {
                if (message instanceof LoadGameMessage loadMessage) {
                loadGame(loadMessage);
                }
            }
            case NOTIFICATION -> {
                if (message instanceof NotifyGameMessage notifyMessage) {
                    notification(notifyMessage);
                }
            }
            case ERROR -> {
                if (message instanceof ErrorServerMessage errorMessage) {
                    foundError(errorMessage);
                }
            }
        }
    }

    private void foundError(ErrorServerMessage message) {
        System.out.println(message.getError());
    }

    private void notification(NotifyGameMessage message) {
        System.out.println(message.getMessage());
    }

    private void loadGame(LoadGameMessage message) {
        printGame(message.getGame(), role);
        game = message.getGame();
    }

    public void run() {
        System.out.println("Welcome to Chess! Type 'help' to get started");
        Scanner scanner = new Scanner(System.in);
        var result = "";
        while (!result.equals("quit")) {
            String user;
            if (inGame) {
                user = "In_Game";
            } else if (loggedIn) {
                user = "Logged_In";
            } else {
                user = "Logged_Out";
            }
            System.out.print( user + " >>> ");
            String line = scanner.nextLine();
            try {
                result = evaluate(line);
                if (result.equals("quit")) {
                    System.out.println("quiting application");
                }
                System.out.println(result);
            } catch (Exception ex) {
                System.out.println(ex.getMessage());
            }
        }
    }

    private String evaluate(String input) {
        String[] inputs = input.toLowerCase().split(" ");
        try {
            if (!loggedIn) {
                return switch (inputs[0]) {
                    case "help" -> help();
                    case "quit" -> "quit";
                    case "login" -> login(inputs);
                    case "register" -> register(inputs);
                    default -> throw new SecurityException("Cannot perform action");
                };
            }
            if (inGame) {
                return switch (inputs[0]) {
                    case "help" -> help();
                    case "redraw" -> redraw();
                    case "leave" -> leave();
                    case "move" -> makeMove(inputs);
                    case "resign" -> resign();
                    case "highlight" -> highlightMoves(inputs);
                    default -> throw new SecurityException("Cannot perform action");
                };
            }
            return switch (inputs[0]) {
                case "help" -> help();
                case "quit" -> quit();
                case "logout" -> logout();
                case "create" -> create(inputs);
                case "list" -> list();
                case "play" -> play(inputs);
                case "observe" -> observe(inputs);
                default -> throw new SecurityException("Cannot perform action");
            };
        } catch (Exception ex) {
            return ex.getMessage();
        }
    }

    private String highlightMoves(String[] inputs) {
        if (inputs.length != 2) {
            throw new IllegalArgumentException("Incorrect number of arguments");
        }
        if (!inputs[1].matches("[a-h][1-8]")) {
            throw new IllegalArgumentException("Not a valid move");
        }
        String[] input = inputs[1].split("");
        int getPos = Character.toLowerCase(input[0].charAt(0)) - 'a' + 1;
        int getCol = Integer.parseInt(input[1]);
        ChessPosition pos = new ChessPosition(getCol, getPos);
        Collection<ChessMove> moves = game.validMoves(pos);
        if (game.getBoard().getPiece(pos) == null) {
            throw new IllegalArgumentException("No piece selected");
        }
        printGameWithMoves(game, role, moves);
        return "";
    }

    private String resign() throws Exception {
        serverFacade.resign(authToken, currGameId);
        if (role != "observer") {
            inGame = false;
            currGameId = -1;
            game = null;
            role = null;
        }
        return "";
    }

    private String makeMove(String[] inputs) throws Exception {
        if (inputs.length != 3 && inputs.length != 4) {
            throw new IllegalArgumentException("Incorrect number of arguments");
        }
        if (!inputs[1].matches("[a-h][1-8]") || !inputs[2].matches("[a-h][1-8]")) {
            throw new IllegalArgumentException("Input valid moves");
        }
        String[] input = inputs[1].split("");
        int getPos = Character.toLowerCase(input[0].charAt(0)) - 'a' + 1;
        int getCol = Integer.parseInt(input[1]);
        ChessPosition start = new ChessPosition(getCol, getPos);
        input = inputs[2].split("");
        getPos = Character.toLowerCase(input[0].charAt(0)) - 'a' + 1;
        getCol = Integer.parseInt(input[1]);
        ChessPosition end = new ChessPosition(getCol, getPos);
        ChessPiece.PieceType pieceType = null;
        if (game.getBoard().getPiece(start) == null) {
            throw new IllegalArgumentException("Choose a position with your color chess piece");
        }
        if (game.getBoard().getPiece(start).getPieceType() == ChessPiece.PieceType.PAWN) {
            if (role.equals("white") && end.getRow() == 8) {
                switch (inputs[3]) {
                    case "queen" -> pieceType = ChessPiece.PieceType.QUEEN;
                    case "knight" -> pieceType = ChessPiece.PieceType.KNIGHT;
                    case "bishop" -> pieceType = ChessPiece.PieceType.BISHOP;
                    case "rook" -> pieceType = ChessPiece.PieceType.ROOK;
                    default -> throw new IllegalArgumentException("not a valid piece promotion type");
                }
            } else if (role.equals("black") && end.getRow() == 1) {
                switch (inputs[3]) {
                    case "queen" -> pieceType = ChessPiece.PieceType.QUEEN;
                    case "knight" -> pieceType = ChessPiece.PieceType.KNIGHT;
                    case "bishop" -> pieceType = ChessPiece.PieceType.BISHOP;
                    case "rook" -> pieceType = ChessPiece.PieceType.ROOK;
                    default -> throw new IllegalArgumentException("not a valid piece promotion type");
                }
            }
        }
        ChessMove move = new ChessMove(start, end, pieceType);
        serverFacade.makeMove(authToken, currGameId, move);
        return "";
    }

    private String leave() throws Exception {
        inGame = false;
        serverFacade.leave(authToken, currGameId);
        currGameId = -1;
        game = null;
        role = null;
        return "leaving game";
    }

    private String redraw() {
        printGame(game, role);
        return "";
    }

    private String quit() {
        logout();
        return "quit";
    }

    private String help() {
        if (!loggedIn) {
            return """
                    - help - shows available commands (depends on if signed in or not)
                    - quit - closes the program
                    - login <USERNAME> <PASSWORD> - sign in with pre-existing user
                    - register <USERNAME> <PASSWORD> <EMAIL> - make a new user
                    """;
        }
        if (inGame) {
            return """
                    - help - shows available commands
                    - redraw - redraws the current game board
                    - leave - leaves current game, but not as a resignation
                    - move <START POSITION> <END POSITION> - makes a chess move
                    - resign - forfeits the current game
                    - highlight <CHESS POSITION> - highlights legal moves for the selected chess piece
                    """;
        }
        return """
                    - help - shows available commands (depends on if signed in or not)
                    - quit - closes the program
                    - logout - signs out current user
                    - list - shows current games available to the current user
                    - create <ID> - creates a Chess game with ID as a name
                    - play <ID> [WHITE|BLACK] - joins Chess game with name ID as WHITE/BLACK
                    - observe <ID> - joins Chess game with name ID as an observer
                    """;
    }

    private String login(String[] inputs) {
        try {
            if (inputs.length != 3) {
                throw new IllegalArgumentException("Error: incorrect number of arguments");
            }
            AuthData authData = serverFacade.loginUser(new LoginRequest(inputs[1], inputs[2]));
            user = authData.username();
            authToken = authData.authToken();
            loggedIn = true;
            return "logged in as " + inputs[1];
        } catch (Exception ex) {
            return ex.getMessage();
        }
    }

    private String register(String[] inputs) {
        try {
            if (inputs.length != 4) {
                throw new IllegalArgumentException("Error: incorrect number of arguments");
            }
            AuthData authData = serverFacade.registerUser(new UserData(inputs[1], inputs[2], inputs[3]));
            user = authData.username();
            authToken = authData.authToken();
            loggedIn = true;
            return "registered as " + inputs[1];
        } catch (Exception ex) {
            return ex.getMessage();
        }
    }

    private String logout() {
        try {
            serverFacade.logoutUser(new LogoutRequest(authToken));
            loggedIn = false;
            authToken = null;
            user = null;
            return "logged out";
        } catch (Exception ex) {
            return "Error: failed to log out";
        }
    }

    private String create(String[] inputs) {
        try {
            if (inputs.length != 2) {
                throw new IllegalArgumentException("Error: incorrect number of arguments");
            }
            CreateGameResponse res = serverFacade.createGame(new CreateGameRequest(authToken, inputs[1]));
            return "Game with name " + inputs[1] + " created";
        } catch (Exception ex) {
            return ex.getMessage();
        }
    }

    private String list() {
        try {
            var gameList = serverFacade.listGames(authToken);
            int index = 0;
            StringBuilder response = new StringBuilder();
            System.out.println("List of Games on Server");
            if (gameList.isEmpty()) {
                System.out.println("No available games on server");
            } else {
                for (var game : gameList) {
                    String whiteUser;
                    String blackUser;
                    if (game.whiteUsername() == null) {
                        whiteUser = "None";
                    } else {
                        whiteUser = game.whiteUsername();
                    }
                    if (game.blackUsername() == null) {
                        blackUser = "None";
                    } else {
                        blackUser = game.blackUsername();
                    }
                    index++;
                    String currGame = Integer.toString(index) + "- Game name: " + game.gameName() +
                            ". White Player: " + whiteUser + ". Black Player: " + blackUser + ". GameID: "
                            + Integer.toString(game.gameID());
                    response.append(currGame).append("\n");
                }
            }
            return response.toString();
        } catch (Exception ex) {
            return ex.getMessage();
        }
    }

    private String play(String[] inputs) {
        try {
            if (inputs.length != 3) {
                throw new IllegalArgumentException("Error: incorrect number of arguments");
            }
            try {
                var temp = Integer.parseInt(inputs[1]);
            } catch (Exception ex) {
                throw new IllegalArgumentException("Error: not a valid game ID");
            }
            if (!inputs[2].equals("white") && !inputs[2].equals("black")) {
                throw new IllegalArgumentException("Error: must be join game as WHITE or BLACK player");
            }
            currGameId = Integer.parseInt(inputs[1]);
            serverFacade.joinGame(authToken, Integer.parseInt(inputs[1]), inputs[2]);
            inGame = true;
            if (inputs[2].equals("white")) {
                role = "white";
            } else if (inputs[2].equals("black")) {
                role = "black";
            } else {
                role = "observer";
            }
            return "joining game";
        } catch (Exception ex) {
            return ex.getMessage();
        }
    }

    private String observe(String[] inputs) {
        try {
            if (inputs.length != 2) {
                throw new IllegalArgumentException("Error: incorrect number of arguments");
            }
            try {
                var temp = Integer.parseInt(inputs[1]);
            } catch (Exception ex) {
                throw new IllegalArgumentException("Error: not a valid Game ID");
            }
            currGameId = Integer.parseInt(inputs[1]);
            serverFacade.joinGame(authToken, Integer.parseInt(inputs[1]), "observer");
            inGame = true;
            role = "observer";
            return "";
        } catch (Exception ex) {
            return ex.getMessage();
        }

    }

    private void printGame(ChessGame game, String playerColor) {
        printGameWithMoves(game, playerColor, new ArrayList<ChessMove>());
    }

    private void printGameWithMoves(ChessGame game, String playerColor, Collection<ChessMove> moves) {
        System.out.print("\n");
        String columns = "   A  B  C  D  E  F  G  H  ";
        ChessPosition start = null;
        String color;
        if (playerColor.equals("black")) {
            columns = "   H  G  F  E  D  C  B  A  ";
        }
        System.out.println(columns);
        for (int i = 1; i < 9; i++) {
            if (playerColor.equals("black")) {
                System.out.print(String.valueOf(i) + " ");
            } else {
                System.out.print(String.valueOf(9-i) + " ");
            }
            if (!moves.isEmpty()) {
                for (var item : moves) {
                    start = item.getStartPosition();
                    break;
                }
            }
            for (int j = 1; j < 9; j++) {
                if (i%2 == 0) {
                    if (j%2 == 0) {
                        System.out.print(SET_BG_COLOR_WHITE);
                        color = "light";
                    } else {
                        System.out.print(SET_BG_COLOR_DARK_GREY);
                        color = "dark";
                    }
                } else {
                    if (j%2 == 0) {
                        System.out.print(SET_BG_COLOR_DARK_GREY);
                        color = "dark";
                    } else {
                        System.out.print(SET_BG_COLOR_WHITE);
                        color = "light";
                    }
                }
                ChessPosition pos;
                if (playerColor.equals("black")) {
                    pos = new ChessPosition(i, 9-j);
                } else {
                    pos = new ChessPosition(9-i, j);
                }
                if (moves.contains(new ChessMove(start, pos, null))) {
                    if (color.equals("light")) {
                        System.out.print(SET_BG_COLOR_GREEN);
                    } else {
                        System.out.print(SET_BG_COLOR_DARK_GREEN);
                    }
                }
                ChessPiece piece;
                if (playerColor.equals("black")) {
                    piece = game.getBoard().getPiece(new ChessPosition(i, 9-j));
                } else {
                    piece = game.getBoard().getPiece(new ChessPosition(9-i, j));
                }
                if (piece != null) {
                    if (piece.getTeamColor() == ChessGame.TeamColor.BLACK) {
                        System.out.print(SET_TEXT_COLOR_RED);
                    } else {
                        System.out.print(SET_TEXT_COLOR_BLUE);
                    }
                    switch (piece.getPieceType()) {
                        case KING -> System.out.print(" K ");
                        case QUEEN -> System.out.print(" Q ");
                        case ROOK -> System.out.print(" R ");
                        case BISHOP -> System.out.print(" B ");
                        case KNIGHT -> System.out.print(" N ");
                        default -> System.out.print(" P ");
                    }
                } else {
                    System.out.print("   ");
                }
            }
            System.out.print(RESET_TEXT_COLOR);
            System.out.print(RESET_BG_COLOR);
            if (playerColor.equals("black")) {
                System.out.println(" " + String.valueOf(i));
            } else {
                System.out.println(" " + String.valueOf(9-i));
            }
        }
        System.out.println(columns);
    }
}
