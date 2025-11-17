package common;

import java.io.Serializable;
import java.util.LinkedHashSet;
import java.util.Set;

public class GameState implements Serializable {
    // palavra e exibição
    public String secret;
    public String masked;
    public String hint; // dica
    public Set<Character> used = new LinkedHashSet<>();

    // tentativas
    public int maxAttempts = 6;
    public int attemptsLeft = 6;       // COOP (compartilhado)
    public int[] playerAttempts = new int[3]; // COMP (por jogador, até 3)

    // jogadores
    public String[] players = new String[3]; // até 3
    public int currentPlayerId = -1;         // 1..playerCount
    public int winner = 0; // 0=em jogo, >0=id vencedor, -1=derrota coletiva

    // placar
    public int[] wins = new int[3];
    public int draws = 0;
    public int round = 1;

    // rematch
    public boolean[] wantsRematch = new boolean[3];
    public boolean rematchDenied = false;

    // modo
    public String mode = null; // "COOP" ou "COMP"
    public String[] modeVotes = new String[3];
    public boolean modeChosen = false;
    public boolean modeVoteConflict = false; // 🔔 alerta de divergência

    // render/versão
    public int version = 0;

    public static String maskFrom(String secret, Set<Character> used) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < secret.length(); i++) {
            char ch = secret.charAt(i);
            if (ch == ' ') { sb.append("  "); continue; }
            char up = Character.toUpperCase(ch);
            sb.append(used.contains(up) ? up : '_').append(' ');
        }
        return sb.toString().trim();
    }

    // desenha a forca a partir da quantidade de ERROS (0..6)
    public String gallows(int errors) {
        int x = errors;
        String[] lines = {
                " +---+",
                " |   |",
                " " + (x>=1?"O":" ") + "   |",
                (x>=3?"/":" ") + (x>=2?"|":" ") + (x>=4?"\\":" ") + "  |",
                (x>=5?"/":" ") + " " + (x>=6?"\\":" ") + "  |",
                "     |",
                "======"
        };
        return String.join("\n", lines);
    }
}
