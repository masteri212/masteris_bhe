package com.masteri.bhe.reactor;

import com.masteri.bhe.block.entity.ReactorCoreBlockEntity;
import com.masteri.bhe.config.ReactorConfig;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

/**
 * What a Reactor Redstone Port does. Most channels read one of the reactor's numbers out as a redstone signal, 0 to
 * 15 (for comparators, Create's Redstone Links and Nixie Tubes, a custom alarm...). The control channels go the other
 * way: a redstone pulse into the port presses a console button.
 */
public enum RedstoneChannel {
    /** 0..100% as 0..15 (the same as a Reactor Port's comparator). */
    STABILITY,
    /** Ring stress, 0..100% as 0..15. */
    STRESS,
    /** Spin either way: the safe limit is 7-8, twice it is 15. */
    SPIN,
    /** Spin-to-RF efficiency, 0..100% as 0..15 (0 without the axial stabilizers). */
    RESONANCE,
    /** The disc's lean either way: 0 level, 15 at the tipping point. */
    WOBBLE,
    /** Total mass: 8 at the ignition minimum, 15 at twice it. */
    MASS,
    /** The core's stored charge, empty to full. */
    ENERGY,
    /** Time left on the current countdown (stall, fault, pre-meltdown, meltdown): 15 when it starts, down to 1; 0 if none. */
    COUNTDOWN,
    /** How bad it is: offline 0, stable 1, shutting down 2, warning 4, stall 6, fault 7, pre-meltdown 10, meltdown 13 and 15. */
    STATE,
    /** 15 while anything is wrong that sounds the alarm (stall, fault, pre-meltdown, meltdown), muted or not. */
    ALARM,
    /** 15 while the alarm is actually sounding: as ALARM, but off while the console's alarm is muted. */
    ALARM_SOUNDING,
    /** How many failures are going on at once: the current one and every one running underneath it. */
    FAILURES,
    /** How many stabilizers the core can't power. */
    UNPOWERED,
    /** How many stabilizers' Breaker Panels are overcharged (0..4). */
    BREAKERS,
    /** Input: a redstone pulse presses VENT. Like the console, pulse once to arm, again within 5 seconds to fire. */
    VENT_CONTROL(ReactorCoreBlockEntity.BUTTON_VENT),
    /** Input: a redstone pulse presses SCRAM. */
    SCRAM_CONTROL(ReactorCoreBlockEntity.BUTTON_SCRAM),
    /** Input: a redstone pulse mutes the alarm, or turns it back on. */
    MUTE_CONTROL(ReactorCoreBlockEntity.BUTTON_MUTE);

    private static final RedstoneChannel[] ALL = values();

    /** The console button a pulse presses, or -1 for a channel that reads out. */
    private final int button;

    RedstoneChannel() {
        this(-1);
    }

    RedstoneChannel(int button) {
        this.button = button;
    }

    public boolean isInput() {
        return button >= 0;
    }

    public int button() {
        return button;
    }

    public String translationKey() {
        return "gui.masteris_bhe.redstone_channel." + name().toLowerCase();
    }

    public RedstoneChannel cycle(int step) {
        return ALL[Math.floorMod(ordinal() + step, ALL.length)];
    }

    public static RedstoneChannel byName(String name) {
        for (RedstoneChannel c : ALL) if (c.name().equals(name)) return c;
        return STABILITY;
    }

    /** The signal this channel puts out for {@code core} (0 with no core, or for a control channel). */
    public int signal(@Nullable ReactorCoreBlockEntity core) {
        if (core == null || isInput()) return 0;
        ReactorReadout r = core.getData()::get;
        ReactorState state = r.state();
        return switch (this) {
            case STABILITY -> scale(r.stability(), 100);
            case STRESS -> scale(r.stress(), 100);
            case SPIN -> scale(Math.abs((double) r.rpm()), 2.0 * ReactorConfig.SAFE_RPM.get());
            case RESONANCE -> scale(r.efficiency(), 100);
            case WOBBLE -> scale(Math.abs(r.wobble()), 100);
            case MASS -> scale(r.mass(), 8.0 * ReactorConfig.MIN_MASS_PER_STABILIZER.get());
            case ENERGY -> scale(Integer.toUnsignedLong(r.energy()), core.energyCapacity());
            case COUNTDOWN -> state.isAlarm() && core.getDangerProgress(0) < 1
                    ? Math.max(1, (int) Math.ceil(15 * (1 - core.getDangerProgress(0)))) : 0;
            case STATE -> switch (state) {
                case OFFLINE -> 0;
                case STABLE -> 1;
                case SHUTTING_DOWN -> 2;
                case WARNING -> 4;
                case DISC_STALL -> 6;
                case IGNITION_FAULT, SHUTDOWN_FAULT -> 7;
                case PRE_MELTDOWN -> 10;
                case MELTDOWN_1 -> 13;
                case MELTDOWN_2 -> 15;
            };
            case ALARM -> state.isAlarm() ? 15 : 0;
            case ALARM_SOUNDING -> state.isAlarm() && !r.alarmMuted() ? 15 : 0;
            case FAILURES -> Math.min(15, core.activeFailures());
            case UNPOWERED -> Math.min(15, r.unpoweredStabilizers());
            case BREAKERS -> Integer.bitCount(r.breakerMask() & 0b1111);
            default -> 0;
        };
    }

    private static int scale(double value, double full) {
        if (full <= 0) return 0;
        return Mth.clamp((int) Math.round(value / full * 15), 0, 15);
    }
}
