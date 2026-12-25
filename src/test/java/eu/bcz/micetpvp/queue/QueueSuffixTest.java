package eu.bcz.micetpvp.queue;

import eu.bcz.micetpvp.kittype.KitType;
import org.bukkit.ChatColor;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

public class QueueSuffixTest {

    @Test
    public void queueSuffixStaysWithin16CharsForFireballFightAndAllLongKitNames() {
        KitType fireball = new KitType("FireballFight");
        fireball.setDisplayName("Fireball Fight");
        String fbfUnranked = QueueHandler.formatQueueSuffix(fireball, false);
        String fbfRanked = QueueHandler.formatQueueSuffix(fireball, true);
        assertEquals(ChatColor.AQUA + "[Fireball]", fbfUnranked);
        assertEquals(ChatColor.RED + "[Fireball]", fbfRanked);
        assertTrue(fbfUnranked.length() <= 16);
        assertTrue(fbfRanked.length() <= 16);

        KitType emeraldRush = new KitType("EmeraldRush");
        emeraldRush.setDisplayName("Emerald Rush");
        String erSuffix = QueueHandler.formatQueueSuffix(emeraldRush, false);
        assertEquals(ChatColor.AQUA + "[Emerald Rush]", erSuffix);
        assertEquals(16, erSuffix.length());

        KitType noDebuff = new KitType("NODEBUFF");
        noDebuff.setDisplayName("No Debuff");
        assertEquals(ChatColor.AQUA + "[No Debuff]", QueueHandler.formatQueueSuffix(noDebuff, false));

        KitType ultraLong = new KitType("SuperLongCustomMode");
        ultraLong.setDisplayName("&bSuper Long Custom Mode Name");
        String longSuffix = QueueHandler.formatQueueSuffix(ultraLong, false);
        assertTrue(longSuffix.length() <= 16);
        assertTrue(longSuffix.startsWith(ChatColor.AQUA + "["));
        assertTrue(longSuffix.endsWith("]"));
    }
}
