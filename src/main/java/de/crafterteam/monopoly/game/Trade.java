package de.crafterteam.monopoly.game;

import de.crafterteam.monopoly.board.BoardData;
import de.crafterteam.monopoly.board.Field;
import de.crafterteam.monopoly.util.Msg;

import java.util.Set;
import java.util.TreeSet;

/** Handelsangebot zwischen zwei Konten: Felder und Geld in beide Richtungen. */
public final class Trade {

    public final Account from, to;
    public final Set<Integer> give = new TreeSet<>(), take = new TreeSet<>();
    public long giveMoney, takeMoney;
    /** Runden Mietfreiheit: giveFree = from gewährt to, takeFree = to gewährt from */
    public int giveFree, takeFree;

    public Trade(Account from, Account to) {
        this.from = from;
        this.to = to;
    }

    /** null = gültig */
    public String validate(Game g) {
        if (from.bankrupt || to.bankrupt) return "Ein Konto ist bankrott.";
        if (give.isEmpty() && take.isEmpty() && giveMoney == 0 && takeMoney == 0 && giveFree == 0 && takeFree == 0) return "Das Angebot ist leer.";
        for (int i : give) {
            if (g.owner(i) != from) return BoardData.get(i).name() + " gehört nicht mehr " + from.name + ".";
            if (built(g, i)) return "Auf der Farbgruppe von " + BoardData.get(i).name() + " stehen Häuser.";
        }
        for (int i : take) {
            if (g.owner(i) != to) return BoardData.get(i).name() + " gehört nicht mehr " + to.name + ".";
            if (built(g, i)) return "Auf der Farbgruppe von " + BoardData.get(i).name() + " stehen Häuser.";
        }
        if (from.money < giveMoney) return from.name + " hat nicht genug Geld.";
        if (to.money < takeMoney) return to.name + " hat nicht genug Geld.";
        return null;
    }

    private static boolean built(Game g, int i) {
        Field f = BoardData.get(i);
        if (f.group() == null || !f.group().buildable()) return false;
        for (Field o : BoardData.group(f.group())) if (g.houses(o.index()) > 0) return true;
        return false;
    }

    public String summary() {
        StringBuilder sb = new StringBuilder();
        sb.append(from.color.tag()).append(from.name).append(" <mut>gibt ");
        part(sb, give, giveMoney, giveFree);
        sb.append(" <mut>– ").append(to.color.tag()).append(to.name).append(" <mut>gibt ");
        part(sb, take, takeMoney, takeFree);
        return sb.toString();
    }

    private static void part(StringBuilder sb, Set<Integer> fields, long money, int free) {
        boolean any = false;
        for (int i : fields) {
            sb.append(any ? "<mut>, " : "").append(BoardData.get(i).display());
            any = true;
        }
        if (money > 0) {
            sb.append(any ? "<mut>, " : "").append("<acc>").append(Msg.money(money));
            any = true;
        }
        if (free > 0) {
            sb.append(any ? "<mut>, " : "").append("<info>").append(free).append(free == 1 ? " Runde" : " Runden").append(" mietfrei");
            any = true;
        }
        if (!any) sb.append("<dim>nichts");
    }
}
