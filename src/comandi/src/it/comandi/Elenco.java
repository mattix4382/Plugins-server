package it.comandi;

import java.util.*;

/** Tutti i comandi dei giocatori normali: serve per /help e per la lista che si vede scrivendo "/". */
final class Elenco {
    record Voce(String nome, String uso, String cosa) { }
    record Sezione(String titolo, List<Voce> voci) { }
    private static Voce v(String uso, String cosa) { return new Voce(uso.split(" ")[0], uso, cosa); }

    static final List<Sezione> SEZIONI = List.of(
        new Sezione("Base", List.of(
            v("menu", "Il menu con tutto quello che ti serve"),
            v("help [pagina]", "Questa lista di comandi"),
            v("setting", "Accendi o spegni chat, tpa, mob, night vision..."),
            v("afk", "Zona AFK: ogni ora prendi $200k"),
            v("kit", "I tuoi kit"),
            v("ec", "Apri la tua ender chest"),
            v("cambiapassword <vecchia> <nuova>", "Cambia la password del login"),
            v("collega", "Collega il tuo account Discord"),
            v("scollega", "Scollega il tuo account Discord"))),
        new Sezione("Viaggiare", List.of(
            v("spawn", "Torna allo spawn"),
            v("rtp [nether|end]", "Vai in un posto a caso"),
            v("rtpq", "Vai in un posto a caso insieme a uno sfidante"),
            v("sethome <nome>", "Salva una casa dove sei"),
            v("home [nome]", "Torna a casa"),
            v("homelist", "Le tue case"),
            v("delhome <nome>", "Cancella una casa"),
            v("back", "Torna dov'eri prima"),
            v("warp [nome]", "Vai in un luogo del server"))),
        new Sezione("Tpa", List.of(
            v("tpa <giocatore>", "Chiedi di andare da un giocatore"),
            v("tpahere <giocatore>", "Chiedi a un giocatore di venire da te"),
            v("tpaccept", "Accetta la richiesta"),
            v("tpdecline", "Rifiuta la richiesta"),
            v("tpauto <giocatore> <on|off>", "Accetta sempre da solo le sue tpa"))),
        new Sezione("Soldi", List.of(
            v("shop", "Compra oggetti"),
            v("sell", "Vendi i tuoi oggetti"),
            v("worth", "Quanto vale l'oggetto che hai in mano"),
            v("ah", "Asta: compra e vendi con gli altri"),
            v("order", "Ordini: paga chi ti porta gli oggetti"),
            v("shopgui", "Crea il tuo oggetto con incantesimi e trim"),
            v("bal", "Quanti soldi hai"),
            v("baltop", "I più ricchi del server"),
            v("pay <giocatore> <soldi>", "Manda soldi a un giocatore"),
            v("bounty <giocatore> <soldi>", "Metti una taglia su un giocatore"))),
        new Sezione("PvP e team", List.of(
            v("duel <giocatore> [soldi]", "Sfida un giocatore: gli oggetti non si perdono"),
            v("spec <giocatore>", "Guarda un duel"),
            v("train", "Allenati da solo"),
            v("party", "Fai squadra per i duel"),
            v("team", "Crea o gestisci il tuo team"),
            v("tc <messaggio>", "Scrivi solo al tuo team"))),
        new Sezione("Chat e altro", List.of(
            v("msg <giocatore> <messaggio>", "Messaggio privato"),
            v("r <messaggio>", "Rispondi all'ultimo messaggio"),
            v("ignore <giocatore>", "Non vedere più i suoi messaggi"),
            v("nv", "Vedi al buio"),
            v("mobspawn <on|off>", "Mostri vicino a te sì o no"),
            v("sb", "Mostra o nascondi la tabella a destra"),
            v("disc <link> <nome>", "Disco con la tua canzone"),
            v("img <link> [2x2]", "Mappa con la tua immagine"),
            v("skin <nome>", "Cambia la tua skin"))));

    /** nella lista "/" ma non in /help: servono solo per entrare */
    private static final Set<String> ENTRATA = Set.of("login", "register");
    private static final Map<String, Voce> NOMI = new HashMap<>();
    static { for (Sezione s : SEZIONI) for (Voce x : s.voci()) NOMI.put(x.nome(), x); }

    static boolean daVedere(String comando) { return NOMI.containsKey(comando) || ENTRATA.contains(comando); }
}
