package common;

import java.rmi.Remote;
import java.rmi.RemoteException;

public interface GameService extends Remote {
    int join(String name) throws RemoteException;
    GameState getState() throws RemoteException;

    // votação do modo (C=cooperativo, P=competitivo)
    void voteMode(int playerId, String mode) throws RemoteException;

    boolean guessLetter(int playerId, char letter) throws RemoteException;
    boolean guessWord(int playerId, String word) throws RemoteException;

    void voteRematch(int playerId, boolean want) throws RemoteException;

    String status(int playerId) throws RemoteException;
}
