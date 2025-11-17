package client;

import common.GameService;
import common.GameState;

import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.util.Scanner;

public class ForcaClient {
    private static void clear() {
        try { System.out.print("\u001B[H\u001B[2J"); System.out.flush(); } catch (Exception ignored) {}
    }

    public static void main(String[] args) throws Exception {
        String host = (args.length > 0) ? args[0] : "localhost";
        Registry reg = LocateRegistry.getRegistry(host, 1099);
        GameService svc = (GameService) reg.lookup("GameService");
        Scanner sc = new Scanner(System.in);

        System.out.print("Seu nome: ");
        String name = sc.nextLine().trim();
        int id = svc.join(name);
        int lastVersion = -1;

        while (true) {
            GameState s = svc.getState();

            if (s.version != lastVersion) {
                clear();

                // COOP: boneco do grupo | COMP: boneco pessoal do cliente
                if (s.modeChosen) {
                    if ("COOP".equals(s.mode)) {
                        int errors = s.maxAttempts - s.attemptsLeft;
                        System.out.println(s.gallows(errors));
                    } else {
                        int myAttempts = s.playerAttempts[Math.max(0, id - 1)];
                        int myErrors = s.maxAttempts - myAttempts;
                        System.out.println("(Seu boneco)\n" + s.gallows(myErrors));
                    }
                }

                System.out.println("\n" + svc.status(id));

                // alerta de conflito de votos
                if (!s.modeChosen && s.modeVoteConflict) {
                    System.out.println("\n⚠️ Votos divergentes. TODOS precisam escolher o mesmo modo.");
                }

                lastVersion = s.version;
            }

            // votação do modo
            if (!s.modeChosen) {
                String myVote = null;
                if (s.modeVotes != null && id - 1 >= 0 && id - 1 < s.modeVotes.length) {
                    myVote = s.modeVotes[id - 1]; // voto deste jogador
                }

                if (myVote == null) {
                    System.out.print("\nEscolha modo (C cooperativo / P competitivo): ");
                    String opt = sc.nextLine().trim().toUpperCase();
                    if (!opt.isEmpty()) {
                        svc.voteMode(id, opt);
                    }
                } else {
                    System.out.println("\nVocê já votou: " + myVote +
                            ". Aguardando os outros jogadores decidirem...");
                    Thread.sleep(500);
                }
                continue;
            }


            // jogo em andamento
            if (s.winner == 0) {
                if (s.currentPlayerId == id) {
                    System.out.print("\nSua vez. (L)etra ou (P)alavra? ");
                    String type = sc.nextLine().trim().toLowerCase();
                    if (type.startsWith("l")) {
                        System.out.print("Letra: ");
                        String in = sc.nextLine().trim();
                        if (!in.isEmpty()) svc.guessLetter(id, in.charAt(0));
                    } else if (type.startsWith("p")) {
                        System.out.print("Palavra: ");
                        String word = sc.nextLine().trim();
                        if (!word.isEmpty()) svc.guessWord(id, word);
                    }
                } else {
                    Thread.sleep(300);
                }
                continue;
            }

            // terminou a rodada
            if (s.rematchDenied) {
                System.out.println("\nRematch recusado. Obrigado por jogar!");
                break;
            }

            boolean jaVotou = s.wantsRematch[id - 1];
            if (!jaVotou) {
                System.out.print("\nJogar de novo? (s/n): ");
                String ans = sc.nextLine().trim().toLowerCase();
                svc.voteRematch(id, ans.startsWith("s"));
            } else {
                Thread.sleep(300);
            }
        }
    }
}
