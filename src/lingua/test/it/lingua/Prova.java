package it.lingua;
import java.io.*; import java.util.*;
import net.kyori.adventure.text.*; import net.kyori.adventure.text.format.*; import net.kyori.adventure.text.event.*;
public class Prova {
  static String leggi(Component c){ StringBuilder b=new StringBuilder(); vai(c,Style.empty(),b,new Style[1]); return b.toString(); }
  static void vai(Component c, Style s, StringBuilder b, Style[] u){ s=c.style().merge(s,Style.Merge.Strategy.IF_ABSENT_ON_TARGET);
    String t=c instanceof TextComponent x?x.content():"<"+((TranslatableComponent)c).key()+">";
    if(!t.isEmpty()){ if(!s.equals(u[0])) b.append("[").append(s.color()==null?"":s.color()).append(s.decoration(TextDecoration.BOLD)==TextDecoration.State.TRUE?"*":"").append(s.clickEvent()!=null?"@":"").append(s.hoverEvent()!=null?"H("+leggi((Component)s.hoverEvent().value())+")":"").append("]"); u[0]=s; b.append(t);} for(Component f:c.children()) vai(f,s,b,u); }
  static Component v(String s){ return Component.text(s); }
  public static void main(String[] a) throws Exception {
    Motore m=new Motore(new FileInputStream("res/dizionario.txt")); System.out.println("frasi "+m.quante);
    List<Component> p=new ArrayList<>();
    for(String s:new String[]{"§5§lAccesso §8» §cPassword sbagliata. §7(3 tentativi)","§a§lVITTORIA!","§6§lMISSIONI §8» §7§eHai §f3 §emissioni da fare oggi. Scrivi §f/missioni","§6§lMISSIONI §8» §7§eHai §f1 §emissione da fare oggi. Scrivi §f/missioni",
      "§b§l⚔ §8» §7Sfida inviata a §eMattix4382 §7(§fSpada§7)§7 con scommessa §a10k§7. Scade tra 60 secondi.","§8§lSHOP §8» §6§lCibo (1/3)","§7Prezzo: §d150 shards","§a● Acceso","§fPippo §cha spento le richieste di tpa.","§f✦ Hai ricevuto la §f§lPuff§f! §7(600 utilizzi)",
      "§7Utilizzi rimasti: §f12§7/600","§d✦ §fOra ci sono §d3 §fspawner Zombie in questo blocco.","§c⚔ Sei in combattimento con §fPippo§c! §7(15s) §c— Se esci, §4muori e perdi i tuoi oggetti§c!","§7Dura §d3 giorni§7, poi si distrugge","Uccidi 25 zombie","§6§lSharpness V","§8Statistiche di Pippo","§eClic destro per riscattarlo","§7Ciao a tutti ragazzi come va","§e§lKit"," §8• §7and 4 more in §e/ah history","§8[§6AH§8] §ePippo §7listed §f64x Stone §7for §6$5k§7. §e/ah","§6§l⚡ PAROLA VELOCE §8» §7Il primo che scrive §e§lcreeper §7in chat vince §a$5k§7! §8(30 secondi)","§7La tua §6§lSell Axe §7è scaduta.","§6✦ §7La tua §6§lSell Axe §7è scaduta.","§8Mazza","Il giocatore Pippo non è mai entrato nel server.","§eInventario pieno! Il resto rimane nell'ordine."})
      p.add(v(s));
    p.add(Component.text("│",TextColor.color(0x9D4EDD)).append(Component.text(" ")).append(Component.text("Soldi",NamedTextColor.GRAY)));
    TextComponent.Builder g=Component.text(); String w="GIOCATORE"; for(int i=0;i<w.length();i++) g.append(Component.text(""+w.charAt(i),TextColor.color(0xE0AAFF-i*0x000800)).decorate(TextDecoration.BOLD)); p.add(g.build());
    p.add(Component.text("Purchased ",NamedTextColor.GREEN).append(Component.text("5x ",NamedTextColor.WHITE)).append(Component.translatable("item.minecraft.diamond",NamedTextColor.WHITE)).append(Component.text(" for ")).append(Component.text("$100",NamedTextColor.GOLD)).append(Component.text(".")));
    p.add(Component.text("/menu",TextColor.color(0xE0AAFF)).append(Component.text(" » ",NamedTextColor.DARK_GRAY)).append(Component.text("Il menu con tutto quello che ti serve",NamedTextColor.GRAY)).hoverEvent(HoverEvent.showText(Component.text("Clicca per scriverlo"))).clickEvent(ClickEvent.suggestCommand("/menu ")));
    p.add(Component.text("Benvenuto, ",NamedTextColor.GRAY).append(Component.text("Pippo",NamedTextColor.WHITE)).append(Component.newline()).append(Component.text("Online 3")).append(Component.newline()).append(Component.text("/bal",TextColor.color(0xC77DFF))).append(Component.text(" per i soldi  ")).append(Component.text("•",NamedTextColor.DARK_GRAY)).append(Component.text("  ")).append(Component.text("/ah",TextColor.color(0xC77DFF))).append(Component.text(" per comprare")));
    p.add(Component.text("Verrai teletrasportato tra ").color(TextColor.color(0x00FB9A)).append(Component.text("5").decorate(TextDecoration.BOLD)).append(Component.text(" secondi, non muoverti…")));
    for(Component c:p){ System.out.println("IT0 "+leggi(c)); for(String l:Motore.LINGUE){ Component r=m.traduci(c,l,false); if(r!=null) System.out.println("  "+l+" "+leggi(r)); } }
    long t0=System.nanoTime(); for(int i=0;i<20000;i++) m.traduci(v("§7Online "+i+" xyz abc def ghi"),"en",false); System.out.println("nuovo us "+(System.nanoTime()-t0)/20000/1000.0);
    t0=System.nanoTime(); for(int i=0;i<200000;i++) m.traduci(v("§7Prezzo: §d150 shards"),"en",false); System.out.println("ripetuto us "+(System.nanoTime()-t0)/200000/1000.0);
  }
}
