package eu.bcz.micetpvp.Micet.botduel;

import net.minecraft.util.com.mojang.authlib.GameProfile;
import net.minecraft.util.com.mojang.authlib.properties.Property;
import org.bukkit.craftbukkit.v1_7_R4.entity.CraftPlayer;
import org.bukkit.entity.Player;

enum BotSkin {

    NOOB(
            "ewogICJ0aW1lc3RhbXAiIDogMTcyNTQ0ODg0MjA0MCwKICAicHJvZmlsZUlkIiA6ICIxODA1Y2E2MmM0ZDI0M2NiOWQxYmY4YmM5N2E1YjgyNCIsCiAgInByb2ZpbGVOYW1lIiA6ICJSdWxsZWQiLAogICJzaWduYXR1cmVSZXF1aXJlZCIgOiB0cnVlLAogICJ0ZXh0dXJlcyIgOiB7CiAgICAiU0tJTiIgOiB7CiAgICAgICJ1cmwiIDogImh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvNjAzODZmZjNhYTYxZTM0YjUxY2E5MTkwYzlkOGZiZmMyNjQxMzcwZjQzZjQzZDJjOWI2OTlhNmIwOTZlZDk4ZCIKICAgIH0KICB9Cn0=",
            "fbrlBuEGFYMoActGK3hhfeXT7+OLCcuSSE4WPHEo9PeieckI+DnfTapJgi2Tu96K376xl4WRKmDKrLBnODMf/qU7wL3Zf9UZyyvVpnabwDtSVfigEdcFKW0kaiwgXpr13oSwt1T1HzL4XOo+8mbOxGf6l3HgSwkS+feqTm6yvlE3bO3ARJKfcWeb6IDi7AjLGPYoFPyTv6mrrQ5IfzRPS1pVdsUW49ZWFlNTuxHOQnd1Rdq0ZOVdHCScSPVAGHLYruMTmLElX1mVeaVAZacjNPndjjcQ9ILo2MtW4Opk8jP+kBtACT4nhFqQc4o8klxfyy/qgwYTADMKkuQ1+G4VUXvQhecMvGs9eH+Ed+r08V9qKWo+WDxnxDWBcnwMzZdXvgO7u9BbN1bO1PI540mPAaDOjfys5rsm7GfOKFM/HC3BcyL0Leq5rEGGP09NxwoojvknnRMoPfqgJvhj830Xn9Rrp8TUtp2az7oRL5r7W1NEc38+sWCUQKTIUiKUfpOKF7LMAV1NxOb+kF0VIp6K2KB438zpwgsfmi6PCvjai27CEjrxmvddJ3pLaBl6slucuJLKrpe4BPW+YIpIOH37bUauUlhRkGMICNYKLuoVreTBZsVKvQUuID8UA3z/JUAEAx/fjl5Z/x8/ON4u2Tjvxx0SaOdn/DpkAgDahbMdVz8="
    ),
    PRO(
            "ewogICJ0aW1lc3RhbXAiIDogMTYyMzMyMDM0Njg4NywKICAicHJvZmlsZUlkIiA6ICIyM2YxYTU5ZjQ2OWI0M2RkYmRiNTM3YmZlYzEwNDcxZiIsCiAgInByb2ZpbGVOYW1lIiA6ICIyODA3IiwKICAic2lnbmF0dXJlUmVxdWlyZWQiIDogdHJ1ZSwKICAidGV4dHVyZXMiIDogewogICAgIlNLSU4iIDogewogICAgICAidXJsIiA6ICJodHRwOi8vdGV4dHVyZXMubWluZWNyYWZ0Lm5ldC90ZXh0dXJlL2FjZWM3OTRiYTlhYzc1NTE0OWE5ODI4YTIzOTE3MWY1N2ZiYWQ4NTEzNTFhZGRmYTEzYmNjNTgzZGZmYWI2MWQiCiAgICB9CiAgfQp9",
            "yjlIhIheUEKokpTipDyD8GE8txbnugoKqZuZjWBs4qSi3lsrcqQOjCpp9ROOvwy2rcBf6WQCBiAi7DeuD0GqmEFPdWNQY4DkkC9tVK6X3BbN+Xv00LTfQEtOrxu4qGPjo2LzRMFf5ECJKZTZ63lOclQScokJ6pYNX1isCqIVye02DhkNire4S/aCa0DFhH1H0ZKtw6nM/qpay8A9DSHklQg0gibOoUqTWpIKNPz9L6c5IdAczarwKcfOxYYrRkHbw+DhLVwVE1gsBCfn1swlXGJY51Dad7RWaph3171fN9XkO7wEeHCR3/mcCMamkSDDtBxFC/2cuLWjHmyrJiApyIpBrelcViVtDToSSwDSXSiMfxmgROxlWG6I/V2nDGFUruDincyYLXtBCSWF0ZSup+MwLSzKCyG/xc944BARZmz9up0BZRQzmINGm3sg1vvOpB1M2nz+vuBt4Rhbgm542h0wilk0qcctsP6Hjj6U4hA+Y2af953LXUnnP05xMZY6KjB/PnFlX66dYElPUeS1ZZ5j3yGXrIU4CjThQ9r7JqBQCfFZduBfntrDtwzFJ3mB0QQpG0lqmcnCBA3MVOOPQ7gD2fdXf7vHkX2wop7dKOeeq7V4lHm+q9RZ2WjcQ5D+lIGX8myHzzUOPKxwy96PO6XaCzXHdMKMNZaHJbzD+wk="
    ),
    BCZ(
            "ewogICJ0aW1lc3RhbXAiIDogMTc4Mzg5NTIwNzg2NywKICAicHJvZmlsZUlkIiA6ICJiYjcxMzlkMjA2MDY0NWFiYjZlZWM1N2RlYWU2ZTJhMiIsCiAgInByb2ZpbGVOYW1lIiA6ICJCQ1oiLAogICJzaWduYXR1cmVSZXF1aXJlZCIgOiB0cnVlLAogICJ0ZXh0dXJlcyIgOiB7CiAgICAiU0tJTiIgOiB7CiAgICAgICJ1cmwiIDogImh0dHA6Ly90ZXh0dXJlcy5taW5lY3JhZnQubmV0L3RleHR1cmUvOTViZmM1MTZmZTViNWMyOGYwZDcxMDQyYzNjOTM4N2UzZTZiMTA0MWM3NjVmNGNmOTg4ZTc4OTUyZjAxNmEyNCIKICAgIH0KICB9Cn0=",
            "ez3yZdpqoFS39D5giEAiShKne+2CNipE4Ceh86xrxp/imJaTlhbibLCgUSKlJfQPi5q8yiR78MqaNmE9RWj5q+ruYlv19DthSv3F+duVOPFsUTXyX1pN1ytAeUTV6YKjEPSLChYK/0GHtS7ifvNmmRkw/T4e/13a5PyR1zllQhdIUS8NTQGyU3Lp7t4XP8T61fMIsdEkEt9jCIEUnEodQKrJtznRqhtg4FGFRv8WHIzBUupjyLrN0DUdR0W020n+hpwRewbQJaWhXP6ApEZae0rDoBzq637HqifZLdcgTF6SymzyTXh53Nlo9PpYL3VkCEe0XkTvTMlFRweJSsJa+VeUeKlgNbfZ4B+GEMdntftvSkm0dJApjDyuqFhjUvXgtReuOMHjTOPEyKTAZrTWNO4j4jetW/sip/s48Ynfs8ZiBEp4OAF4MMvAe0aclUCnJ5pqbGPZp4DxTElR3vyrKCpYr6UV4Tsyc/e9iY1cDFlFsayDvZtU3kfBXloh467QfWzWUP/5URjT2ioH7rm9lNTTJRjD2IY1p8snDvh3pq/4X6zj9X2wIfooFOjIV3ixg4Ry3jke6lOrXr5aBOEs4uwGVOBxyfXl8oPR6IoUoFgxmSYpL8uafbsc7f5iPLdqRlTypoqOpZ6TbQTrd3Ol5ZiQVYoGSaSh0sim99qUo4Y="
    );

    private final String value;
    private final String signature;

    BotSkin(String value, String signature) {
        this.value = value;
        this.signature = signature;
    }

    static BotSkin forDifficulty(BotDifficulty difficulty) {
        if (difficulty == BotDifficulty.NOOB) {
            return NOOB;
        }
        return difficulty == BotDifficulty.PRO ? PRO : BCZ;
    }

    void apply(Player player) {
        GameProfile profile = ((CraftPlayer) player).getProfile();
        profile.getProperties().removeAll("textures");
        profile.getProperties().put("textures", new Property("textures", value, signature));
    }
}
