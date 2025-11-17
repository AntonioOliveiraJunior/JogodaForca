package server;

import common.GameService;
import common.GameState;

import java.rmi.RemoteException;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.rmi.server.UnicastRemoteObject;
import java.security.SecureRandom;
import java.util.*;

public class ForcaServer extends UnicastRemoteObject implements GameService {
    private final Object lock = new Object();
    private final GameState st = new GameState();
    private int playerCount = 0;                // 1..3
    private final SecureRandom rnd = new SecureRandom();

    // Palavras reais (ANIMAIS e OBJETOS) com dicas
    private static final Map<String, String> WORDS_WITH_HINTS;
    static {
        Map<String, String> m = new LinkedHashMap<>();
        // ANIMAIS
        m.put("CACHORRO", "Animal doméstico");
        m.put("GATO", "Animal doméstico");
        m.put("ELEFANTE", "Animal grande");
        m.put("TARTARUGA", "Réptil de casco");
        m.put("GIRAFA", "Pescoço longo");
        m.put("LEAO", "Felino selvagem");
        m.put("TUCANO", "Ave de bico grande");
        m.put("PANDA", "Ursídeo preto e branco");
        m.put("GOLFINHO", "Mamífero marinho");
        m.put("COELHO", "Orelhas longas");
        // OBJETOS
        m.put("CADEIRA", "Móvel");
        m.put("MESA", "Móvel");
        m.put("TESOURA", "Ferramenta de corte");
        m.put("LIVRO", "Objeto de leitura");
        m.put("GARRAFA", "Recipiente");
        m.put("MOCHILA", "Acessório de costas");
        m.put("RELOGIO", "Marca o tempo");
        m.put("TELEFONE", "Comunicação");
        m.put("CHAVE", "Abre portas");
        m.put("LANTERNA", "Emite luz portátil");
        WORDS_WITH_HINTS = Collections.unmodifiableMap(m);
    }

    protected ForcaServer() throws RemoteException {
        super();
        newRound(true);
    }

    @Override
    public int join(String name) throws RemoteException {
        synchronized (lock) {
            if (playerCount >= st.players.length)
                throw new RemoteException("Sala cheia (máximo 3).");
            int id = ++playerCount; // 1..3
            st.players[id - 1] = name;
            if (st.currentPlayerId == -1) st.currentPlayerId = 1;
            bump();
            System.out.println("[JOIN] " + name + " -> id=" + id);
            return id;
        }
    }

    @Override
    public GameState getState() throws RemoteException {
        synchronized (lock) {
            GameState copy = deepCopy(st);
            if (st.winner == 0) copy.secret = null; // não revela antes do fim
            return copy;
        }
    }

    @Override
    public void voteMode(int playerId, String mode) throws RemoteException {
        synchronized (lock) {
            if (st.modeChosen) return;
            String mv = mode == null ? "" : mode.trim().toUpperCase(Locale.ROOT);
            st.modeVotes[playerId - 1] = mv;
            bump();

            // todos votaram?
            boolean allVoted = playerCount > 0;
            for (int i = 0; i < playerCount; i++)
                if (st.modeVotes[i] == null) allVoted = false;
            if (!allVoted) return;

            // unanimidade
            String first = st.modeVotes[0];
            boolean allSame = true;
            for (int i = 1; i < playerCount; i++)
                if (!first.equals(st.modeVotes[i])) allSame = false;

            if (allSame) {
                st.mode = (first.startsWith("P") || first.startsWith("COMP")) ? "COMP" : "COOP";
                st.modeChosen = true;
                st.modeVoteConflict = false;
                System.out.println("Modo definido: " + st.mode);
            } else {
                // conflito -> sinaliza para clientes e zera votos
                st.modeVoteConflict = true;
                Arrays.fill(st.modeVotes, null);
                System.out.println("Votos divergentes. Todos devem concordar.");
            }
            bump();
        }
    }

    @Override
    public boolean guessLetter(int playerId, char letter) throws RemoteException {
        synchronized (lock) {
            if (!isTurn(playerId) || st.winner != 0 || !st.modeChosen) return false;
            char L = Character.toUpperCase(letter);
            if (!Character.isLetter(L) || st.used.contains(L)) return false;

            st.used.add(L);
            boolean hit = reveal(L);
            if (!hit) applyError(playerId);

            evaluateEnd(playerId);
            if (st.winner == 0) nextTurn();
            bump();
            return true;
        }
    }

    @Override
    public boolean guessWord(int playerId, String word) throws RemoteException {
        synchronized (lock) {
            if (!isTurn(playerId) || st.winner != 0 || !st.modeChosen) return false;
            String W = (word == null ? "" : word.trim().toUpperCase(Locale.ROOT));
            if (W.isEmpty()) return false;

            boolean ok = W.equals(st.secret);
            if (ok) {
                st.masked = GameState.maskFrom(st.secret, allLettersOf(st.secret));
                st.winner = playerId;
                st.wins[playerId - 1]++;
            } else {
                applyError(playerId);
                evaluateEnd(playerId);
                if (st.winner == 0) nextTurn();
            }
            bump();
            return true;
        }
    }

    @Override
    public void voteRematch(int playerId, boolean want) throws RemoteException {
        synchronized (lock) {
            if (st.winner == 0) return;
            st.wantsRematch[playerId - 1] = want;
            if (!want) { st.rematchDenied = true; bump(); return; }

            boolean allYes = playerCount > 0;
            for (int i = 0; i < playerCount; i++)
            if (!st.wantsRematch[i]) allYes = false;
        if (allYes) newRound(false);
        bump();
    }
    }

    @Override
    public String status(int playerId) throws RemoteException {
        synchronized (lock) {
            StringBuilder sb = new StringBuilder();

            if (!st.modeChosen) {
                sb.append("\nEscolha o modo: (C) Cooperativo | (P) Competitivo\n");
                if (st.modeVoteConflict)
                    sb.append("⚠️ Votos divergentes! TODOS devem escolher o mesmo modo.\n");
                sb.append("Votos: ");
                for (int i = 0; i < playerCount; i++)
                    sb.append("P").append(i + 1).append(":").append(st.modeVotes[i] == null ? "—" : st.modeVotes[i]).append(" ");
                return sb.toString();
            }

            sb.append("Modo atual: ").append(st.mode.equals("COOP") ? "🟩 Cooperativo" : "🔶 Competitivo").append("\n");
            sb.append("💡 Dica: ").append(st.hint).append("\n");
            sb.append("Palavra: ").append(st.masked).append("\n");

            // letras erradas (globais)
            if (!st.used.isEmpty()) {
                StringBuilder wrong = new StringBuilder();
                for (char c : st.used) {
                    if (st.secret.indexOf(c) < 0) { // não está na palavra
                        wrong.append(c).append(' ');
                    }
                }
                if (wrong.length() > 0) {
                    sb.append("Letras erradas: ").append(wrong).append("\n");
                }
            }



            if (this.st.mode.equals("COOP")) {
                // No modo cooperativo, o boneco é desenhado só no cliente.
                sb.append("Tentativas do grupo: ").append(this.st.attemptsLeft).append("\n");
            } else {
                sb.append("Tentativas por jogador: ");
                for (int i = 0; i < this.playerCount; ++i) {
                    sb.append(this.st.players[i]).append("=").append(this.st.playerAttempts[i]);
                    if (i < this.playerCount - 1) {
                        sb.append(" | ");
                    }
                }
                sb.append("\n");
            }



            if (st.winner == 0) {
                sb.append("Vez de: ").append(st.players[st.currentPlayerId - 1]);
            } else if (st.winner > 0) {
                sb.append("\n🏆 Vencedor: ").append(st.players[st.winner - 1])
                        .append(" — Palavra: ").append(st.secret);
            } else {
                sb.append("\n💀 Todos perderam! Palavra: ").append(st.secret);
            }
            return sb.toString();
        }
    }

    // ===== Helpers =====
    private void newRound(boolean first) {
        // escolhe palavra real com dica
        List<String> keys = new ArrayList<>(WORDS_WITH_HINTS.keySet());
        String chosen = keys.get(rnd.nextInt(keys.size()));
        st.secret = chosen;
        st.hint = WORDS_WITH_HINTS.get(chosen);

        st.used.clear();
        st.masked = GameState.maskFrom(st.secret, st.used);
        st.attemptsLeft = st.maxAttempts;
        Arrays.fill(st.playerAttempts, st.maxAttempts);
        st.winner = 0;
        Arrays.fill(st.wantsRematch, false);
        st.rematchDenied = false;

        if (!first) {
            st.round++;
            // alterna quem começa entre P1, P2 e P3 ciclicamente
            if (playerCount >= 1) {
                st.currentPlayerId = ((st.round - 1) % Math.max(playerCount, 1)) + 1;
            }
        } else if (st.currentPlayerId == -1) {
            st.currentPlayerId = 1;
        }
        bump();
    }

    private void applyError(int playerId) {
        if ("COOP".equals(st.mode)) st.attemptsLeft--;
        else st.playerAttempts[playerId - 1]--;
    }

    private void evaluateEnd(int playerId) {
        // completou palavra?
        if (!st.masked.contains("_")) { st.winner = playerId; st.wins[playerId - 1]++; return; }

        if ("COOP".equals(st.mode)) {
            if (st.attemptsLeft <= 0) { st.winner = -1; st.draws++; }
        } else {
            boolean allDead = true;
            for (int i = 0; i < playerCount; i++)
                if (st.playerAttempts[i] > 0) { allDead = false; break; }
            if (allDead) { st.winner = -1; st.draws++; }
        }
    }

    private void nextTurn() {
        if (playerCount <= 1) return;
        int next = st.currentPlayerId + 1;
        if (next > playerCount) next = 1;
        st.currentPlayerId = next;
    }

    private boolean reveal(char L) {
        boolean hit = false;
        for (char c : st.secret.toCharArray())
            if (Character.toUpperCase(c) == L) hit = true;
        st.masked = GameState.maskFrom(st.secret, st.used);
        return hit;
    }

    private Set<Character> allLettersOf(String s) {
        Set<Character> set = new HashSet<>();
        for (char c : s.toCharArray())
            if (Character.isLetter(c)) set.add(Character.toUpperCase(c));
        return set;
    }

    private boolean isTurn(int playerId) { return st.currentPlayerId == playerId; }

    private GameState deepCopy(GameState s) {
        GameState g = new GameState();
        g.secret = s.secret; g.masked = s.masked; g.hint = s.hint;
        g.used = new LinkedHashSet<>(s.used);
        g.maxAttempts = s.maxAttempts; g.attemptsLeft = s.attemptsLeft;
        g.playerAttempts = Arrays.copyOf(s.playerAttempts, s.playerAttempts.length);
        g.players = Arrays.copyOf(s.players, s.players.length);
        g.currentPlayerId = s.currentPlayerId; g.winner = s.winner;
        g.wins = Arrays.copyOf(s.wins, s.wins.length); g.draws = s.draws; g.round = s.round;
        g.wantsRematch = Arrays.copyOf(s.wantsRematch, s.wantsRematch.length);
        g.rematchDenied = s.rematchDenied;
        g.mode = s.mode; g.modeVotes = Arrays.copyOf(s.modeVotes, s.modeVotes.length);
        g.modeChosen = s.modeChosen; g.modeVoteConflict = s.modeVoteConflict;
        g.version = s.version;
        return g;
    }

    private void bump() { st.version++; }

    public static void main(String[] args) throws Exception {
        try { LocateRegistry.createRegistry(1099); } catch (RemoteException ignored) {}
        Registry r = LocateRegistry.getRegistry();
        r.rebind("GameService", new ForcaServer());
        System.out.println("Servidor da Forca (até 3 jogadores) com COOP/COMP + dica ativo!");
    }
}
