package eu.bcz.micetpvp.nomisplace;

import net.hylist.profile.CraftKnockbackProfile;
import net.hylist.profile.KnockbackProfile;
import org.spigotmc.SpigotConfig;

import java.util.Arrays;
import java.util.Objects;

/** An immutable match-local choice. Custom profiles never enter the server profile manager. */
public final class KbSelection {
    public static final String MINEHQ = "MineHQ2018";
    public static final String MMC = "MMC2017";
    public static final String MMC_UNVERSIONED = "MMC";
    public static final String SYUU = "SYUU";

    private final String preset;
    private final double[] values;
    private final boolean replaceExistingVelocity;
    private final long knockbackDelayMillis;

    private KbSelection(String preset, double[] values, boolean replaceExistingVelocity, long knockbackDelayMillis) {
        this.preset = preset;
        this.values = values == null ? null : values.clone();
        this.replaceExistingVelocity = replaceExistingVelocity;
        this.knockbackDelayMillis = knockbackDelayMillis;
    }

    public static KbSelection preset(String name) {
        if (!MINEHQ.equals(name) && !MMC.equals(name) && !MMC_UNVERSIONED.equals(name) && !SYUU.equals(name))
            throw new IllegalArgumentException("Unknown NoMisPlace KB preset: " + name);
        return new KbSelection(name, null, false, 0);
    }

    public static KbSelection custom(double horizontal, double vertical, double verticalLimit) {
        KnockbackProfile base = SpigotConfig.knockbackManager == null ? null
                : SpigotConfig.knockbackManager.getGlobalProfile();
        return customFromBase(base, horizontal, vertical, verticalLimit);
    }

    public static KbSelection parseCustomInput(String input) {
        KnockbackProfile base = SpigotConfig.knockbackManager == null ? null
                : SpigotConfig.knockbackManager.getGlobalProfile();
        return parseCustomFromBase(base, input);
    }

    static KbSelection parseCustomFromBase(KnockbackProfile base, String input) {
        String[] parts = input == null ? new String[0] : input.trim().split("\\s+");
        if (parts.length != 3) throw new IllegalArgumentException("Enter exactly three numbers: horizontal vertical verticalLimit.");
        double[] parsed = new double[3];
        for (int i = 0; i < 3; i++) {
            if (!parts[i].matches("[+-]?(?:[0-9]+(?:\\.[0-9]*)?|\\.[0-9]+)(?:[eE][+-]?[0-9]+)?"))
                throw new IllegalArgumentException("Use finite decimal numbers for horizontal vertical verticalLimit.");
            parsed[i] = Double.parseDouble(parts[i]);
        }
        return customFromBase(base, parsed[0], parsed[1], parsed[2]);
    }

    static KbSelection customFromBase(KnockbackProfile base, double horizontal, double vertical, double verticalLimit) {
        if (!Double.isFinite(horizontal) || !Double.isFinite(vertical) || !Double.isFinite(verticalLimit))
            throw new IllegalArgumentException("KB values must be finite numbers.");
        if (base == null) throw new IllegalArgumentException("Server global KB profile is missing.");
        double[] values = snapshot(base);
        values[1] = horizontal == 0 ? 0 : horizontal;
        values[2] = vertical == 0 ? 0 : vertical;
        values[3] = verticalLimit == 0 ? 0 : verticalLimit;
        return new KbSelection(null, values, base.isReplaceExistingVelocity(), base.getKnockbackDelayMillis());
    }

    public boolean isCustom() { return preset == null; }
    public String getDisplayName() {
        return isCustom() ? "Custom KB (" + values[1] + ", " + values[2] + ", " + values[3] + ")" : preset;
    }

    /** Returns null only when a named server profile has disappeared. */
    public KnockbackProfile resolve() {
        if (preset != null) return SpigotConfig.knockbackManager == null ? null
                : SpigotConfig.knockbackManager.getProfileByName(preset);
        CraftKnockbackProfile profile = new CraftKnockbackProfile("NoMisPlace-Temporary");
        double[] v = values;
        profile.setFriction(v[0]);
        profile.setHorizontal(v[1]);
        profile.setVertical(v[2]);
        profile.setVerticalLimit(v[3]);
        profile.setExtraHorizontal(v[4]);
        profile.setExtraVertical(v[5]);
        profile.setRecoilMultiplier(v[6]);
        profile.setHorizontalMinMultiplier(v[7]);
        profile.setHorizontalMaxMultiplier(v[8]);
        profile.setVerticalMinMultiplier(v[9]);
        profile.setVerticalMaxMultiplier(v[10]);
        profile.setAirVerticalMinMultiplier(v[11]);
        profile.setAirVerticalMaxMultiplier(v[12]);
        profile.setHorizontalDirectionBlend(v[13]);
        profile.setStrafeHorizontalMultiplier(v[14]);
        profile.setStrafeDirectionInfluence(v[15]);
        profile.setReplaceExistingVelocity(replaceExistingVelocity);
        profile.setKnockbackDelayMillis(knockbackDelayMillis);
        profile.setProjectileHorizontal(v[16]);
        profile.setProjectileVertical(v[17]);
        profile.setFishingRodHorizontal(v[18]);
        profile.setFishingRodVertical(v[19]);
        profile.setArrowHorizontal(v[20]);
        profile.setArrowVertical(v[21]);
        return profile;
    }

    private static double[] snapshot(KnockbackProfile p) {
        return new double[] { p.getFriction(), p.getHorizontal(), p.getVertical(), p.getVerticalLimit(),
                p.getExtraHorizontal(), p.getExtraVertical(), p.getRecoilMultiplier(),
                p.getHorizontalMinMultiplier(), p.getHorizontalMaxMultiplier(),
                p.getVerticalMinMultiplier(), p.getVerticalMaxMultiplier(),
                p.getAirVerticalMinMultiplier(), p.getAirVerticalMaxMultiplier(),
                p.getHorizontalDirectionBlend(), p.getStrafeHorizontalMultiplier(), p.getStrafeDirectionInfluence(),
                p.getProjectileHorizontal(), p.getProjectileVertical(), p.getFishingRodHorizontal(),
                p.getFishingRodVertical(), p.getArrowHorizontal(), p.getArrowVertical() };
    }

    @Override public boolean equals(Object other) {
        if (this == other) return true;
        if (!(other instanceof KbSelection)) return false;
        KbSelection that = (KbSelection) other;
        return Objects.equals(preset, that.preset) && Arrays.equals(values, that.values)
                && replaceExistingVelocity == that.replaceExistingVelocity
                && knockbackDelayMillis == that.knockbackDelayMillis;
    }

    @Override public int hashCode() {
        return 31 * Objects.hash(preset, replaceExistingVelocity, knockbackDelayMillis) + Arrays.hashCode(values);
    }
}
